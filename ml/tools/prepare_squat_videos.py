"""Freeze whole-recording membership, then cache original-clock pose observations.

Source MOVs are read only. Run --manifest-only first. Samples/frames are never
randomly split. No classifier is fitted or final-test score computed here.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import random
import sys
import time
from pathlib import Path

ML = Path(__file__).resolve().parents[1]
PROJECT = ML.parent
CONFIG = ML / "config/squat_depth_v1.json"
DEFAULT_OUTPUT = ML / "data/squat/v1"


def digest(path):
    h = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for chunk in iter(lambda: stream.read(4 * 1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def write(path, value):
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    temporary = path.with_suffix(path.suffix + ".pending")
    temporary.write_text(json.dumps(value, indent=2, allow_nan=False), encoding="utf-8")
    temporary.replace(path)


def freeze(output):
    cfg = json.loads(CONFIG.read_text())
    manifest_path = output / "manifest.json"
    if manifest_path.exists():
        manifest = json.loads(manifest_path.read_text())
        if manifest["config_sha256"] != digest(CONFIG):
            raise ValueError("Experiment configuration changed after membership was frozen.")
        return manifest
    root = Path(cfg["source_root"])
    records = []
    excluded = []
    for folder, label in [("Correct", 0), ("ShallowSquat", 1)]:
        files = sorted(p for p in (root / folder).iterdir() if p.suffix.lower() in (".mov", ".mp4"))
        for path in files:
            relative = path.relative_to(root).as_posix()
            if relative == cfg["exact_duplicate_exclusion"]:
                if digest(path) != digest(root / "ShallowSquat/S3.MOV"):
                    raise ValueError("The provisional duplicate exclusion is no longer an exact duplicate.")
                excluded.append({"relative_path": relative, "reason": "exact_duplicate_of_S3.MOV"})
                continue
            records.append({"id": folder + "__" + path.stem, "relative_path": relative,
                "participant": cfg["participant"], "intended_label": label,
                "label_provenance": "folder_label_and_owner_stated_eight_physical_reps",
                "expected_physical_reps": 8, "bytes": path.stat().st_size,
                "mtime_ns": path.stat().st_mtime_ns})
    # The two clips already explored quantitatively must not become final-test data.
    rng = random.Random(cfg["random_seed"])
    for label in (0, 1):
        rows = [r for r in records if r["intended_label"] == label]
        requested = cfg["split_recordings_per_class"]
        if len(rows) != sum(requested.values()):
            raise ValueError(f"Expected 14 nonduplicate clips in class {label}; found {len(rows)}. Re-audit the source.")
        candidates = [r for r in rows if r["relative_path"] not in cfg["development_pilots_excluded_from_test"]]
        rng.shuffle(candidates)
        test_ids = {r["id"] for r in candidates[:requested["test"]]}
        development = [r for r in rows if r["id"] not in test_ids]
        # Keep the already-explored pilots in fitting, not the validation reserve either.
        validation = [r for r in development if r["relative_path"] not in cfg["development_pilots_excluded_from_test"]]
        rng.shuffle(validation)
        validation_ids = {r["id"] for r in validation[:requested["validation"]]}
        for row in rows:
            row["split"] = "test" if row["id"] in test_ids else "validation" if row["id"] in validation_ids else "train"
    model = PROJECT / "android/app/src/main/assets" / cfg["pose_model"]
    manifest = {"schema_version": "squat-recording-manifest-v1", "client_date": "2026-12-06",
        "source_root": str(root), "config_sha256": digest(CONFIG), "pose_model_sha256": digest(model),
        "split_unit": "whole_original_recording", "participant_count": 1,
        "all_final_test_results_pending": True, "excluded": excluded, "recordings": records}
    write(manifest_path, manifest)
    return manifest


def extract(row, manifest, cfg, output):
    import cv2
    import mediapipe as mp
    from mediapipe.tasks import python
    from mediapipe.tasks.python import vision

    cv2.setNumThreads(1)
    destination = output / "poses" / (row["id"] + ".json")
    source = Path(manifest["source_root"]) / row["relative_path"]
    if source.stat().st_size != row["bytes"] or source.stat().st_mtime_ns != row["mtime_ns"]:
        raise ValueError("Frozen source recording changed: " + row["relative_path"])
    if destination.exists():
        existing = json.loads(destination.read_text())
        if existing["config_sha256"] != manifest["config_sha256"]:
            raise ValueError("Cached extraction configuration mismatch.")
        if existing.get("extraction_version") == "original-clock-zero-origin-v2":
            return {"recording": row["id"], "cached": True, "frames": len(existing["frames"])}
    source_hash = digest(source)
    model = PROJECT / "android/app/src/main/assets" / cfg["pose_model"]
    if digest(model) != manifest["pose_model_sha256"]:
        raise ValueError("Pose model changed during extraction.")
    options = vision.PoseLandmarkerOptions(base_options=python.BaseOptions(model_asset_path=str(model)),
        running_mode=vision.RunningMode.VIDEO, num_poses=1,
        min_pose_detection_confidence=cfg["pose_detection_confidence"],
        min_pose_presence_confidence=cfg["pose_presence_confidence"],
        min_tracking_confidence=cfg["pose_tracking_confidence"])
    cap = cv2.VideoCapture(str(source))
    if not cap.isOpened():
        raise ValueError("Could not open " + str(source))
    cap.set(cv2.CAP_PROP_ORIENTATION_AUTO, 0)
    fps = cap.get(cv2.CAP_PROP_FPS)
    count = int(cap.get(cv2.CAP_PROP_FRAME_COUNT))
    rotation = int(cap.get(cv2.CAP_PROP_ORIENTATION_META))
    if fps <= 0 or rotation not in (0, 90, 180, 270):
        raise ValueError("Unsupported video timing/orientation.")
    thumb_dir = output / "frames" / row["id"]
    thumb_dir.mkdir(parents=True, exist_ok=True)
    samples = []
    next_ms = 0.0
    last_ms = -1
    last_raw_ms = float("-inf")
    source_origin_ms = None
    index = -1
    clock_fallbacks = 0
    started = time.monotonic()
    try:
        with vision.PoseLandmarker.create_from_options(options) as detector:
            while cap.grab():
                index += 1
                raw_ms = cap.get(cv2.CAP_PROP_POS_MSEC)
                if not math.isfinite(raw_ms) or raw_ms <= last_raw_ms:
                    raise ValueError(f"Non-increasing/invalid source timestamp at frame {index}")
                last_raw_ms = raw_ms
                # Some MOV edit lists begin a few milliseconds below zero.
                # Subtract only the constant origin; never invent frame intervals.
                if source_origin_ms is None:
                    source_origin_ms = raw_ms
                normalized_ms = raw_ms - source_origin_ms
                if normalized_ms + 1e-5 < next_ms:
                    continue
                next_ms = normalized_ms + cfg["sample_interval_ms"]
                ok, frame = cap.retrieve()
                if not ok:
                    raise ValueError("A sampled video frame could not be decoded.")
                if rotation == 90:
                    frame = cv2.rotate(frame, cv2.ROTATE_90_CLOCKWISE)
                elif rotation == 180:
                    frame = cv2.rotate(frame, cv2.ROTATE_180)
                elif rotation == 270:
                    frame = cv2.rotate(frame, cv2.ROTATE_90_COUNTERCLOCKWISE)
                scale = cfg["maximum_image_dimension"] / max(frame.shape[:2])
                frame = cv2.resize(frame, None, fx=scale, fy=scale)
                height, width = frame.shape[:2]
                stamp = max(last_ms + 1, round(normalized_ms))
                last_ms = stamp
                result = detector.detect_for_video(mp.Image(image_format=mp.ImageFormat.SRGB,
                    data=cv2.cvtColor(frame, cv2.COLOR_BGR2RGB)), stamp)
                points = [[i, p.x, p.y, p.z, p.visibility, p.presence]
                    for i, p in enumerate(result.pose_landmarks[0])] if result.pose_landmarks else []
                thumb_name = f"{stamp:07d}.jpg"
                if not cv2.imwrite(str(thumb_dir / thumb_name), frame, [cv2.IMWRITE_JPEG_QUALITY, 76]):
                    raise IOError("Could not cache audit frame.")
                samples.append({"time_ms": stamp, "source_frame_index": index,
                    "source_time_ms": raw_ms,
                    "width": width, "height": height, "landmarks": points, "audit_frame": thumb_name})
                if len(samples) % 80 == 0:
                    print(f'{row["id"]}: {len(samples)} samples, {stamp/1000:.1f}s source', flush=True)
    finally:
        cap.release()
    if count > 0 and index + 1 != count:
        raise ValueError(f"Premature decode end: {index+1}/{count} frames")
    result = {"schema_version": "squat-pose-cache-v1", "recording": row, "source_sha256": source_hash,
        "extraction_version": "original-clock-zero-origin-v2", "source_timestamp_origin_ms": source_origin_ms,
        "config_sha256": manifest["config_sha256"], "pose_model_sha256": manifest["pose_model_sha256"],
        "mediapipe_version": mp.__version__, "opencv_version": cv2.__version__,
        "source_fps": fps, "rotation_applied_clockwise_degrees": rotation,
        "source_frame_count": count, "decoded_frames": index + 1, "clock_fallbacks": clock_fallbacks,
        "frames": samples}
    write(destination, result)
    return {"recording": row["id"], "cached": False, "frames": len(samples),
        "poses": sum(bool(s["landmarks"]) for s in samples), "seconds": round(time.monotonic()-started, 1)}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT)
    parser.add_argument("--manifest-only", action="store_true")
    parser.add_argument("--split", choices=["train", "validation", "test"])
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    manifest = freeze(args.output)
    if args.manifest_only:
        print(json.dumps({split: [r["relative_path"] for r in manifest["recordings"] if r["split"] == split]
            for split in ("train", "validation", "test")}, indent=2))
        return
    cfg = json.loads(CONFIG.read_text())
    # Physical extraction may include the test set; no features/metrics are fitted here.
    # Keep only development output in model-selection scripts until the final freeze.
    for row in manifest["recordings"]:
        if args.split and row["split"] != args.split:
            continue
        summary = extract(row, manifest, cfg, args.output)
        print(json.dumps(summary), flush=True)
        with (args.output / "extraction-progress.jsonl").open("a", encoding="utf-8") as stream:
            stream.write(json.dumps(summary) + "\n")


if __name__ == "__main__":
    main()
