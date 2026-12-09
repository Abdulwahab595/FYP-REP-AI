"""Prepare signals or audit complete-cycle features without fitting a model."""
from __future__ import annotations

import argparse
from collections import Counter
import json
from pathlib import Path
import sys

ML = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ML / "src"))
from repai_squat.features import choose_leg, leg_measurement, depth_feature, SIDES
from prepare_squat_videos import digest, write


def sheet(cache, events, features, side, root):
    import cv2
    import numpy as np
    tiles = []
    for index, (event, feature) in enumerate(zip(events, features), 1):
        frame = min(cache["frames"], key=lambda f: abs(f["time_ms"]-event["bottom_ms"]))
        image = cv2.imread(str(root / "frames" / cache["recording"]["id"] / frame["audit_frame"]))
        if image is None:
            raise IOError("Missing cached visual audit frame.")
        points = {int(p[0]): p for p in frame["landmarks"]}
        positions = []
        for joint in SIDES[side]:
            if joint not in points:
                break
            p = points[joint]
            positions.append((int(p[1]*image.shape[1]), int(p[2]*image.shape[0])))
        for a, b in zip(positions, positions[1:]):
            cv2.line(image, a, b, (80, 230, 170), 3)
        tile = np.full((370, 200, 3), 28, np.uint8)
        scale = min(200/image.shape[1], 324/image.shape[0])
        image = cv2.resize(image, None, fx=scale, fy=scale)
        x = (200-image.shape[1])//2
        tile[:image.shape[0], x:x+image.shape[1]] = image
        value = f'P10 {feature["feature"]:.1f}' if feature["eligible"] else "UNASSESSED"
        cv2.putText(tile, f'Cycle {index}: {value}', (4, 342), cv2.FONT_HERSHEY_SIMPLEX, .4, (245,245,245), 1)
        cv2.putText(tile, f'{event["start_ms"]/1000:.1f}-{event["end_ms"]/1000:.1f}s {side}',
                    (4, 360), cv2.FONT_HERSHEY_SIMPLEX, .38, (200,200,200), 1)
        tiles.append(tile)
    if not tiles:
        return
    while len(tiles) % 4:
        tiles.append(np.full_like(tiles[0], 28))
    destination = root / "sheets" / (cache["recording"]["id"] + ".jpg")
    destination.parent.mkdir(parents=True, exist_ok=True)
    cv2.imwrite(str(destination), np.vstack([np.hstack(tiles[i:i+4]) for i in range(0,len(tiles),4)]))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("mode", choices=["signals", "features"])
    parser.add_argument("--root", type=Path, default=ML / "data/squat/v1")
    parser.add_argument("--split", choices=["development", "test"], default="development")
    parser.add_argument("--partial", action="store_true", help="Allow a visibly incomplete diagnostic audit while extraction runs")
    parser.add_argument("--sheets", action="store_true")
    args = parser.parse_args()
    root = args.root
    manifest = json.loads((root / "manifest.json").read_text())
    cfg = json.loads((ML / "config/squat_depth_v1.json").read_text())
    compiled = json.loads((ML.parents[2] / "work/squat-kotlin-checks/compiled-sources.json").read_text(encoding="utf-8-sig"))
    compiled_sources = {Path(s["path"]).name:s for s in compiled["sources"]}
    for source in compiled_sources.values():
        if digest(Path(source["path"])) != source["sha256"]:
            raise ValueError("Compiled motion source changed; recompile before auditing.")
    if digest(ML / "config/squat_depth_v1.json") != manifest["config_sha256"]:
        raise ValueError("Frozen experiment configuration changed.")
    if args.split == "test" and not (root / "model/frozen-model.json").is_file():
        raise ValueError("Final-test audit requires a frozen trained model first.")
    selected = [r for r in manifest["recordings"] if
                (r["split"] == "test") == (args.split == "test")]
    missing = [r["id"] for r in selected if not (root / "poses" / (r["id"]+".json")).is_file()]
    if missing and not args.partial:
        raise ValueError("Pose extraction incomplete: " + ", ".join(missing))
    rows, clip_reports = [], []
    for recording in selected:
        path = root / "poses" / (recording["id"]+".json")
        if not path.is_file():
            continue
        cache = json.loads(path.read_text())
        signal_path = root / ("signals_test" if args.split == "test" else "signals") / path.name
        side, quality = choose_leg(cache["frames"])
        if args.mode == "signals":
            signal = {"recording": recording, "selected_leg": side, "side_quality": quality,
                "pose_cache_sha256": digest(path), "source_sha256": cache["source_sha256"],
                "frames": [{"time_ms": f["time_ms"], **leg_measurement(f, side)} for f in cache["frames"]]}
            write(signal_path, signal)
            continue
        cycle_path = root / ("cycles_test" if args.split == "test" else "cycles") / path.name
        if not cycle_path.is_file():
            if args.partial:
                continue
            raise ValueError("Causal cycle export is missing: " + str(cycle_path))
        cycles = json.loads(cycle_path.read_text())
        if cycles["signal_sha256"] != digest(signal_path) or cycles["observer_config_sha256"] != digest(ML / "config/squat_observer_v1.json"):
            raise ValueError("Signal or motion-settings provenance mismatch.")
        if cycles["selected_leg"] != side:
            raise ValueError("Selected leg changed between geometry and replay.")
        events = [event for event in cycles["events"] if event["status"] == "COMPLETED"]
        features = [depth_feature(cache["frames"], event, side, cfg["quality"]) for event in events]
        for index, (event, feature) in enumerate(zip(events, features), 1):
            rows.append({"rep_key": recording["id"]+f"__cycle{index}", "recording_id": recording["id"],
                "source_sha256": cache["source_sha256"], "participant": recording["participant"],
                "split": recording["split"], "target": recording["intended_label"],
                "label_provenance": recording["label_provenance"], "selected_leg": side,
                "window": event, **feature})
        clip_reports.append({"recording": recording, "selected_leg": side,
            "expected_physical_reps": recording["expected_physical_reps"], "completed_cycles": len(events),
            "eligible_depth_features": sum(f["eligible"] for f in features),
            "quality_exclusions": dict(Counter(reason for f in features for reason in f["reasons"])),
            "other_observations": [e for e in cycles["events"] if e["status"] != "COMPLETED"]})
        if args.sheets:
            sheet(cache, events, features, side, root)
    if args.mode == "features":
        summary = {"schema_version": "squat-feature-audit-v1", "partition": args.split,
            "config_sha256": manifest["config_sha256"], "manifest_sha256": digest(root / "manifest.json"),
            "observer_source_sha256": digest(ML.parent / "android/app/src/main/java/com/repai/dataset/armcheck/CurlCycleObserver.kt"),
            "feature_source_sha256":digest(ML / "src/repai_squat/features.py"),
            "observer_config_sha256": digest(ML / "config/squat_observer_v1.json"),
            "missing_recordings": missing, "partial_diagnostic": bool(missing),
            "visual_review_status": "pending; intended form is not independent per-rep ground truth",
            "recordings": clip_reports, "reps": rows}
        write(root / ("features_test.json" if args.split == "test" else "features_development.json"), summary)
        print(json.dumps({"recordings":len(clip_reports), "cycles":len(rows),
            "eligible":sum(r["eligible"] for r in rows), "missing":len(missing)}, indent=2))
    else:
        print("Prepared selected-leg signals; missing recordings:", len(missing))


if __name__ == "__main__":
    main()
