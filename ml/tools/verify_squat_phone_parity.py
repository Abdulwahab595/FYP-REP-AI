"""Phone-core parity on previously explored caches, never a new holdout score."""
from __future__ import annotations

import argparse
from collections import Counter
import hashlib
import json
import math
from pathlib import Path
import sys

PROJECT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(PROJECT / "ml" / "src"))
from repai_squat.features import depth_feature, score_parameters, sigmoid


def read(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("native", type=Path)
    parser.add_argument("receipt", type=Path)
    args = parser.parse_args()
    data = PROJECT / "ml/data/squat/v1"
    bundle_path = PROJECT / "android/app/src/main/assets/squat_depth_preview_v1.json"
    bundle = read(bundle_path)
    totals = Counter()
    numeric_delta = 0.0
    rows = []
    mapping = {
        "status": "status", "reason": "reason", "start_ms": "start_ms",
        "flexion_peak_ms": "bottom_ms", "end_ms": "end_ms", "confirmed_at_ms": "confirmed_at_ms",
        "start_extension_degrees": "start_knee_degrees", "minimum_elbow_degrees": "minimum_knee_degrees",
        "end_extension_degrees": "end_knee_degrees", "flexion_travel_degrees": "descent_travel_degrees",
        "extension_travel_degrees": "ascent_travel_degrees", "sample_count": "sample_count",
        "maximum_sample_gap_ms": "maximum_gap_ms", "start_evidence": "start_evidence", "end_evidence": "end_evidence",
    }
    for pose_path in sorted((data / "poses").glob("*.json")):
        cache = read(pose_path)
        frozen = read(data / ("cycles_test" if cache["recording"]["split"] == "test" else "cycles") / pose_path.name)
        native = read(args.native / pose_path.name)
        assert native["side"] == frozen["selected_leg"], pose_path.name
        assert len(native["observations"]) == len(frozen["events"]), pose_path.name
        for actual, expected in zip(native["observations"], frozen["events"]):
            for key, other in mapping.items():
                a, b = actual[key], expected[other]
                if isinstance(a, (float, int)) and isinstance(b, (float, int)):
                    delta = abs(a-b)
                    assert delta <= 1e-8, (pose_path.name, key, a, b)
                    numeric_delta = max(numeric_delta, delta)
                else:
                    assert a == b, (pose_path.name, key, a, b)
        completed = [e for e in frozen["events"] if e["status"] == "COMPLETED"]
        assert native["detected_reps"] == len(completed)
        for rep, event in zip(native["reps"], completed):
            expected = depth_feature(cache["frames"], event, frozen["selected_leg"], bundle["quality"])
            actual = rep["input"]
            for key in ("eligible", "reasons", "samples", "reliable_samples", "maximum_reliable_gap_ms", "reliable_bottom_samples"):
                assert actual[key] == expected[key], (pose_path.name, rep["number"], key, actual[key], expected[key])
            if expected["feature"] is None:
                assert actual["feature"] is None
                expected_state, expected_score = "UNKNOWN", None
            else:
                delta = abs(actual["feature"]-expected["feature"])
                assert delta <= 1e-8, (pose_path.name, rep["number"], delta)
                numeric_delta = max(numeric_delta, delta)
                expected_score = sigmoid(score_parameters(bundle["parameters"], expected["feature"]))
                expected_state = "SHALLOW" if expected_score >= bundle["score_margin"] else (
                    "REFERENCE_DEPTH" if expected_score <= 1-bundle["score_margin"] else "UNKNOWN")
            assert rep["result"]["state"] == expected_state
            if expected_score is None:
                assert rep["result"]["uncalibrated_score"] is None
            else:
                assert math.isclose(rep["result"]["uncalibrated_score"], expected_score, abs_tol=1e-12)
            totals[expected_state] += 1
            totals["quality_eligible"] += int(expected["eligible"])
        totals["recordings"] += 1
        totals["observations"] += len(cache["frames"])
        totals["completed_cycles"] += len(completed)
        rows.append({"id": pose_path.stem, "side": native["side"], "cycles": len(completed)})
    assert totals["recordings"] == 28 and totals["observations"] == 3895
    receipt = {
        "purpose": "implementation parity only; all data already explored, no new accuracy claim",
        "totals": dict(totals), "maximum_numeric_delta": numeric_delta,
        "asset_sha256": hashlib.sha256(bundle_path.read_bytes()).hexdigest(),
        "recordings": rows,
    }
    args.receipt.parent.mkdir(parents=True, exist_ok=True)
    args.receipt.write_text(json.dumps(receipt, indent=2)+"\n", encoding="utf-8")
    print(json.dumps({k: v for k, v in receipt.items() if k != "recordings"}, indent=2))


if __name__ == "__main__":
    main()
