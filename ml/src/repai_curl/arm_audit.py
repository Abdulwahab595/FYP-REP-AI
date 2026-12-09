"""Observe both saved traces without claiming either is the physical active arm."""
from collections import Counter, defaultdict
from pathlib import Path
import json
import numpy as np

from .dataset import write_json
from .preprocessing import frame_arrays


def correlation(a, b):
    if np.std(a) < 1e-8 or np.std(b) < 1e-8:
        return None
    return float(np.corrcoef(a, b)[0, 1])


def audit_arms(raw_root, manifest, output_root):
    raw_root, output_root = Path(raw_root), Path(output_root)
    repetitions, sessions = [], []
    for session in manifest["sessions"]:
        if not session["candidate"]:
            continue
        obj = json.loads((raw_root/session["file"]).read_text(encoding="utf-8-sig"))
        rows = []
        for rep in obj["reps"]:
            _, a = frame_arrays(rep["frames"])
            left, right = a[:, 0], a[:, 1]
            lrom, rrom = float(np.ptp(left)), float(np.ptp(right))
            if lrom >= 30 and rrom >= 30:
                pattern = "both_saved_traces_change_substantially"
            elif lrom >= 30:
                pattern = "mostly_left_saved_trace_changes"
            elif rrom >= 30:
                pattern = "mostly_right_saved_trace_changes"
            else:
                pattern = "neither_saved_trace_changes_substantially"
            rows.append({"file":session["file"], "rep_id":rep["rep_id"], "label":session["label"],
                         "left_elbow_range":lrom, "right_elbow_range":rrom,
                         "left_shoulder_range":float(np.ptp(a[:, 2])), "right_shoulder_range":float(np.ptp(a[:, 3])),
                         "elbow_trace_correlation":correlation(left,right),
                         "elbow_change_correlation":correlation(np.diff(left),np.diff(right)),
                         "mean_absolute_elbow_difference":float(np.mean(np.abs(left-right))),
                         "exactly_equal_elbow_values":bool(np.array_equal(left,right)),
                         "observed_trace_pattern":pattern, "physical_active_arm":None})
        repetitions.extend(rows)
        sessions.append({"file":session["file"], "label":session["label"],
                         "median_left_elbow_range":float(np.median([r["left_elbow_range"] for r in rows])),
                         "median_right_elbow_range":float(np.median([r["right_elbow_range"] for r in rows])),
                         "median_trace_correlation":float(np.median([r["elbow_trace_correlation"] for r in rows if r["elbow_trace_correlation"] is not None])),
                         "trace_pattern_counts":dict(Counter(r["observed_trace_pattern"] for r in rows)),
                         "active_arm":None, "side_verification_status":"requires source evidence or controlled replay"})
    class_rows = defaultdict(list)
    for r in repetitions:
        class_rows[r["label"]].append(r)
    result = {"source_fingerprint":manifest["source_fingerprint"],
              "purpose":"Audit saved signal behaviour, not automatic active-arm annotation",
              "heuristic": "30-degree saved range identifies a changing trace only; it is not a form or anatomical-side threshold.",
              "candidate_reps":len(repetitions), "trace_pattern_counts":dict(Counter(r["observed_trace_pattern"] for r in repetitions)),
              "exactly_equal_elbow_trace_reps":sum(r["exactly_equal_elbow_values"] for r in repetitions),
              "classes":{label:{"reps":len(rows),
                                 "median_left_range":float(np.median([r["left_elbow_range"] for r in rows])),
                                 "median_right_range":float(np.median([r["right_elbow_range"] for r in rows])),
                                 "median_correlation":float(np.median([r["elbow_trace_correlation"] for r in rows if r["elbow_trace_correlation"] is not None])),
                                 "trace_pattern_counts":dict(Counter(r["observed_trace_pattern"] for r in rows))}
                         for label,rows in class_rows.items()},
              "sessions":sessions,"reps":repetitions,
              "conclusions_allowed":["Source code calculates two separate angle channels from MediaPipe left/right landmarks.",
                                     "The original collector gates/segments curls from the saved LEFT elbow regardless of the physical active arm.",
                                     "Saved two-arm values do not establish two-arm exercise performance or reliable inactive-arm tracking.",
                                     "Do not copy, synthesize or label an active side solely from range or correlation." ]}
    write_json(output_root/"arm_audit.json",result)
    review_path = output_root/"active_arm_review.json"
    existing = {r["file"]: r for r in json.loads(review_path.read_text(encoding="utf-8"))} if review_path.exists() else {}
    # Preserve human annotations when the same snapshot is audited again.
    write_json(review_path,[existing.get(s["file"], {"file":s["file"],"label":s["label"],"active_arm":None,
               "evidence":None,"status":"unresolved"}) for s in sessions])
    return result
