"""Derive compact regression traces from preserved v0.6 records, without fitting."""
import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "ml/data/development/phone-coach"
DEST = ROOT / "android/app/src/test/resources/curl_finish_phone_replay.json"
STABLE_LEFT = "coach_left_1791307819944_45e3e9ca-1aac-4b21-91e6-5d948abb01cb"
STABLE_LEFT_SHA = "89bc2161792efd466f0fe7ddb65e7983bb4bd44b31ab696548df2eb9e1d8e360"


def main():
    sessions = []
    config = None
    for path in sorted(SOURCE.glob("*.json")):
        raw = path.read_bytes()
        record = json.loads(raw)
        if not record.get("learned_model"):
            continue
        assert record["end_reason"] == "manual_finish"
        digest = hashlib.sha256(raw).hexdigest()
        if record["session_id"] == STABLE_LEFT:
            assert digest == STABLE_LEFT_SHA
        if config is None:
            config = record["observer_config"]
        assert config == record["observer_config"]
        unresolved = [r["returned"]["cycle_id"] for r in record["reps"]
                      if r["returned"]["status"] == "UNKNOWN"]
        expected = [] if record["session_id"] == STABLE_LEFT else unresolved
        arm = record["active_arm"]
        sessions.append({
            "session_id": record["session_id"], "source_sha256": digest,
            "active_arm": arm, "recorded_count": record["detected_reps"],
            "recorded_unresolved_cycle_ids": unresolved,
            "expected_unresolved_cycle_ids": expected,
            "finished_at_model_timestamp_ms": record["finished_at_model_timestamp_ms"],
            "frames": [[f["observation"]["timestamp_ms"],
                        f["observation"]["pixel_scaled_angles"][arm + "_elbow"], f["quality_issue"]]
                       for f in record["frames"]],
        })
    assert len(sessions) == 10
    fixture = {
        "scope": "Regression, not accuracy or new physical-rep truth. Three earlier left-range attempts unconfirmed.",
        "derivation": "Unmodified selected-arm pixel angles, quality and timestamps. Explicit-Finish contract defined before changed replay.",
        "observer_config": config, "sessions": sessions,
    }
    DEST.write_text(json.dumps(fixture, separators=(",", ":")) + "\n", encoding="utf-8")
    print(f"Saved {len(sessions)} sessions / {sum(len(s['frames']) for s in sessions)} frames to {DEST}")


if __name__ == "__main__":
    main()
