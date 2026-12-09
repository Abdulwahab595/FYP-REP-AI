"""Local, reproducible pose extraction for development clips; never a training split.

Use an isolated Python 3.10 environment with video-requirements.txt. Output is
observations, not form ground truth. Both anatomical sides are kept unchanged.
The Android Kotlin geometry/counter are replayed separately on these landmarks.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
from pathlib import Path
import platform

import cv2
import mediapipe as mp
import numpy as np


def digest(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(block)
    return h.hexdigest()


def finite(value):
    return float(value) if value is not None and math.isfinite(value) else None


def extract(path: Path, model: Path, destination: Path, interval_ms: int, height: int):
    capture = cv2.VideoCapture(str(path))
    if not capture.isOpened():
        raise RuntimeError(f"Cannot read {path}")
    # Apply metadata exactly once. Never mirror or stretch the image.
    capture.set(cv2.CAP_PROP_ORIENTATION_AUTO, 0)
    rotation = int(capture.get(cv2.CAP_PROP_ORIENTATION_META)) % 360
    fps = capture.get(cv2.CAP_PROP_FPS)
    expected_frames = int(capture.get(cv2.CAP_PROP_FRAME_COUNT))
    if not math.isfinite(fps) or fps <= 0 or rotation not in (0, 90, 180, 270):
        raise ValueError("Unsupported video timing/orientation")
    options = mp.tasks.vision.PoseLandmarkerOptions(
        base_options=mp.tasks.BaseOptions(model_asset_path=str(model)),
        running_mode=mp.tasks.vision.RunningMode.VIDEO,
        num_poses=1,
        min_pose_detection_confidence=0.5,
        min_pose_presence_confidence=0.5,
        min_tracking_confidence=0.5,
    )
    frames = []
    previous_source_ms = -1.0
    last_sample_ms = -interval_ms
    decoded = 0
    with mp.tasks.vision.PoseLandmarker.create_from_options(options) as tracker:
        while True:
            ok, bgr = capture.read()
            if not ok:
                break
            index = decoded
            decoded += 1
            source_ms = float(capture.get(cv2.CAP_PROP_POS_MSEC))
            if not math.isfinite(source_ms) or source_ms <= previous_source_ms:
                raise ValueError(f"Non-increasing decoder timestamp at frame {index}")
            previous_source_ms = source_ms
            timestamp = round(source_ms)
            if timestamp - last_sample_ms < interval_ms:
                continue
            last_sample_ms = timestamp
            source_height, source_width = bgr.shape[:2]
            if rotation == 90:
                bgr = cv2.rotate(bgr, cv2.ROTATE_90_CLOCKWISE)
            elif rotation == 270:
                bgr = cv2.rotate(bgr, cv2.ROTATE_90_COUNTERCLOCKWISE)
            elif rotation == 180:
                bgr = cv2.rotate(bgr, cv2.ROTATE_180)
            upright_height, upright_width = bgr.shape[:2]
            width = round(upright_width * height / upright_height)
            rgb = cv2.cvtColor(cv2.resize(bgr, (width, height), interpolation=cv2.INTER_AREA), cv2.COLOR_BGR2RGB)
            result = tracker.detect_for_video(mp.Image(image_format=mp.ImageFormat.SRGB, data=np.ascontiguousarray(rgb)), timestamp)
            points = result.pose_landmarks[0] if result.pose_landmarks else []
            landmarks = [dict(index=i, x=finite(p.x), y=finite(p.y), z=finite(p.z), visibility=finite(p.visibility), presence=finite(p.presence)) for i, p in enumerate(points)]
            frames.append(dict(
                source_frame_index=index, timestamp_ms=timestamp,
                source_image_timestamp_ns=round(source_ms * 1_000_000),
                # Video presentation timestamp, NOT a measured live inference arrival.
                received_elapsed_realtime_ms=timestamp,
                geometry=dict(source_width=source_width, source_height=source_height,
                    source_rotation_degrees=rotation, processed_width=width, processed_height=height),
                landmarks=landmarks,
            ))
            if len(frames) % 100 == 0:
                print(f"{path.name}: {len(frames)} observations ({timestamp / 1000:.1f}s)", flush=True)
    capture.release()
    if decoded != expected_frames:
        raise RuntimeError(f"Incomplete decode: {decoded}/{expected_frames}")
    record = dict(
        schema_version="development-video-landmarks-v1", source_file=str(path),
        source_sha256=digest(path), source_bytes=path.stat().st_size,
        model_file=str(model), model_sha256=digest(model),
        mediapipe_version=mp.__version__, opencv_version=cv2.__version__, python_version=platform.python_version(),
        evaluation_role="development_only_not_independent_accuracy_test",
        intended_label_source="owner_filename_not_reviewed_per_rep_ground_truth",
        physical_arm_confirmation="pending_owner", actual_rep_count_confirmation="pending_owner",
        running_mode="VIDEO", num_poses=1, confidence_thresholds=dict(detection=0.5, presence=0.5, tracking=0.5),
        target_sample_interval_ms=interval_ms, decoded_frame_count=decoded, fps_reported=fps,
        timestamp_source="OpenCV decoder CAP_PROP_POS_MSEC rounded to milliseconds",
        geometry_note="Metadata rotation applied once; no mirroring/cropping; aspect-preserving resize. Video frame aspect ratio differs from phone CameraX stream; this is not Android inference parity evidence.",
        timing_note="Offline video processing; timestamps do not measure phone latency or throughput.",
        frames=frames,
    )
    destination.mkdir(parents=True, exist_ok=True)
    output = destination / (path.stem + ".landmarks.json")
    output.write_text(json.dumps(record, allow_nan=False, separators=(",", ":")), encoding="utf-8")
    print(f"Saved {output}: {len(frames)} observations", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("videos", type=Path, nargs="+")
    parser.add_argument("--model", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--sample-interval-ms", type=int, default=83)
    parser.add_argument("--height", type=int, default=640)
    args = parser.parse_args()
    if args.sample_interval_ms <= 0 or args.height < 128:
        parser.error("Positive interval and image height >=128 required")
    for path in args.videos:
        extract(path, args.model, args.output, args.sample_interval_ms, args.height)


if __name__ == "__main__":
    main()
