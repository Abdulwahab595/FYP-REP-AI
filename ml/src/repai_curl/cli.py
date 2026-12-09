import argparse
import json
from pathlib import Path
from .dataset import prepare
from .arm_audit import audit_arms


def main():
    parser = argparse.ArgumentParser(description="REP-AI source audit and preparation; active-arm verification precedes training.")
    parser.add_argument("command", choices=["prepare", "audit-arms"])
    parser.add_argument("--raw", type=Path, default=Path("data/raw"))
    parser.add_argument("--out", type=Path, default=Path("data/prepared/v1"))
    parser.add_argument("--seed", type=int, default=17)
    parser.add_argument("--calibration-per-class", type=int, default=4)
    args = parser.parse_args()
    if args.command == "prepare":
        manifest = prepare(args.raw,args.out,args.seed,args.calibration_per_class)
        print(json.dumps(manifest["summary"], indent=2))
    else:
        manifest = json.loads((args.out/"manifest.json").read_text(encoding="utf-8"))
        # Source integrity is revalidated before any audit of frozen partitions.
        current = prepare(args.raw,args.out,args.seed,args.calibration_per_class)
        assert current["source_fingerprint"] == manifest["source_fingerprint"]
        audit = audit_arms(args.raw,manifest,args.out)
        print(json.dumps({k:audit[k] for k in ("candidate_reps","trace_pattern_counts","exactly_equal_elbow_trace_reps","classes")},indent=2))


if __name__ == "__main__":
    main()
