"""Build source-hashed manifests and session-grouped development partitions."""
from collections import Counter
from pathlib import Path
import hashlib
import json
import numpy as np

from .preprocessing import CONTRACT, FEATURES, LABELS, frame_arrays, resample_rep


def stable_json(value):
    return json.dumps(value, sort_keys=True, separators=(",", ":"), ensure_ascii=False, allow_nan=False)


def fingerprint(value):
    return hashlib.sha256(stable_json(value).encode("utf-8")).hexdigest()


def write_json(path, value):
    path = Path(path)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2, ensure_ascii=False, allow_nan=False) + "\n", encoding="utf-8")


def build_manifest(raw_root, seed=17, calibration_per_class=4):
    raw_root = Path(raw_root)
    if not raw_root.is_dir():
        raise ValueError(f"Raw dataset directory does not exist: {raw_root}")
    if calibration_per_class < 1:
        raise ValueError("Reserve at least one complete session per class for calibration.")
    provenance = json.loads((Path(__file__).resolve().parents[2]/"config/provenance.json").read_text(encoding="utf-8"))
    sessions, reps, source_files, seen = [], [], [], {}
    eligible_frame_signatures = {}
    for path in sorted(p for p in raw_root.rglob("*") if p.is_file()):
        # Intentionally inspect all files: one real session has no .json suffix.
        body = path.read_bytes()
        rel = path.relative_to(raw_root).as_posix()
        try:
            obj = json.loads(body.decode("utf-8-sig"))
        except (ValueError, UnicodeDecodeError) as exc:
            raise ValueError(f"Unrecognized/invalid file in raw snapshot: {rel}") from exc
        if not isinstance(obj, dict) or not isinstance(obj.get("reps"), list):
            raise ValueError(f"Invalid session schema: {rel}")
        digest = hashlib.sha256(body).hexdigest()
        duplicate_of = seen.get(digest)
        seen.setdefault(digest, rel)
        label, exercise = obj.get("label"), obj.get("exercise")
        eligible = duplicate_of is None and exercise == "bicep_curl" and label in LABELS
        reason = "duplicate_content" if duplicate_of else "other_exercise" if exercise != "bicep_curl" else "unsupported_label" if label not in LABELS else None
        source_files.append({"file": rel, "sha256": digest, "bytes": len(body)})
        session = {
            "file": rel, "sha256": digest, "session_id": obj.get("session_id"),
            "stored_user_id": obj.get("user_id"),
            "participant_id": provenance["participant_id"] if exercise == "bicep_curl" else None,
            "participant_identity_basis": provenance["version"] if exercise == "bicep_curl" else "unknown",
            "active_arm": None,
            "exercise": exercise, "label": label, "duplicate_of": duplicate_of,
            "candidate": eligible, "excluded_reason": reason, "rep_count": len(obj["reps"]),
            "annotation_status": "unverified_session_label", "declared_fps": obj.get("fps"),
        }
        sessions.append(session)
        rep_lengths = [len(rep.get("frames", [])) for rep in obj["reps"]]
        seen_rep_ids = set()
        last_timestamp = None
        for position, rep in enumerate(obj["reps"]):
            rid = rep["rep_id"]
            if rid in seen_rep_ids:
                raise ValueError(f"Repeated rep ID in {rel}: {rid}")
            seen_rep_ids.add(rid)
            frames = rep["frames"]
            if rep["frame_count"] != len(frames):
                raise ValueError(f"Frame count mismatch: {rel}, rep {rid}")
            timestamps, angles = frame_arrays(frames)
            if last_timestamp is not None and timestamps[0] <= last_timestamp:
                raise ValueError(f"Non-increasing session timeline in {rel}")
            last_timestamp = timestamps[-1]
            left_rom = float(np.ptp(angles[:, 0]))
            flags = []
            if position == 0 and len(rep_lengths) > 1 and len(frames) > 1.5 * float(np.median(rep_lengths[1:])):
                flags.append("long_first_rep_review")
            if left_rom < 35:
                flags.append("small_left_excursion_review")
            if position == len(obj["reps"]) - 1 and angles[-1, 0] <= angles[:, 0].min() + 3:
                flags.append("last_rep_ends_near_contraction_review")
            if np.diff(timestamps).max() > 250:
                flags.append("sample_gap_over_250ms_review")
            if np.max(np.abs(angles[:, 0] - angles[:, 1])) > 60:
                flags.append("large_bilateral_difference_review")
            if np.any(angles == 0):
                flags.append("zero_angle_review")
            if eligible:
                signature = fingerprint(frames)
                owner = eligible_frame_signatures.get(signature)
                if owner:
                    raise ValueError(f"Repeated exact frame sequence in distinct candidate reps: {owner}, {rel}:{rid}; resolve grouping before splitting.")
                eligible_frame_signatures[signature] = f"{rel}:{rid}"
            reps.append({
                "rep_key": f"{digest}:{rid}", "file": rel, "session_sha256": digest,
                "rep_id": rid, "label": label, "exercise": exercise, "candidate": eligible,
                "excluded_reason": reason, "frame_count": len(frames),
                "first_timestamp": int(timestamps[0]), "last_timestamp": int(timestamps[-1]),
                "duration_ms": float(timestamps[-1] - timestamps[0]), "left_rom_degrees": left_rom,
                "effective_samples_per_second": float((len(frames)-1)*1000/(timestamps[-1]-timestamps[0])),
                "review_flags": flags, "review_status": "pending" if flags else "not_flagged_not_verified",
                "landmark_visibility": "not_recorded", "active_arm": None, "training_ready": False, "split": None,
            })
    assignments = {}
    for label in LABELS:
        rows = [s for s in sessions if s["candidate"] and s["label"] == label]
        if len(rows) <= calibration_per_class:
            raise ValueError(f"Insufficient independent sessions for {label} after calibration reservation.")
        ordered = sorted(rows, key=lambda s: fingerprint([seed, label, s["sha256"]]))
        for i, session in enumerate(ordered):
            assignments[session["sha256"]] = "calibration" if i < calibration_per_class else "development"
    for session in sessions:
        session["split"] = assignments.get(session["sha256"]) if session["candidate"] else None
    for rep in reps:
        if rep["candidate"]:
            rep["split"] = assignments[rep["session_sha256"]]
    counts = {}
    for split in ("development", "calibration"):
        counts[split] = {
            "sessions": sum(s["split"] == split for s in sessions),
            "reps": sum(r["split"] == split for r in reps),
            "classes": dict(Counter(r["label"] for r in reps if r["split"] == split)),
        }
    return {
        "schema_version": 1, "source_fingerprint": fingerprint(source_files),
        "preparation_config": {"seed": seed, "calibration_per_class": calibration_per_class, "contract": CONTRACT, "provenance": provenance},
        "source_files": source_files, "sessions": sessions, "reps": reps,
        "summary": {"source_sessions": len(sessions), "source_reps": len(reps),
                    "duplicate_files": sum(s["duplicate_of"] is not None for s in sessions),
                    "candidate_sessions": sum(s["candidate"] for s in sessions),
                    "candidate_reps": sum(r["candidate"] for r in reps),
                    "candidate_reps_flagged_for_review": sum(r["candidate"] and bool(r["review_flags"]) for r in reps),
                    "splits": counts},
        "limitations": ["Owner confirmed one participant. Session splits cannot measure generalization to other people.",
                        "Single-arm recordings: active side unresolved. Four-channel tensors are audit material, not a frozen model input.",
                        "All legacy data has already been explored; neither partition is a fresh final test.",
                        "Review flags are not verified annotation errors and do not automatically exclude reps.",
                        "Final live geometry, style and continuous segmentation remain unverified."],
    }


def prepare(raw_root, output_root, seed=17, calibration_per_class=4):
    raw_root, output_root = Path(raw_root), Path(output_root)
    manifest = build_manifest(raw_root, seed, calibration_per_class)
    manifest_path = output_root/"manifest.json"
    if manifest_path.exists():
        old = json.loads(manifest_path.read_text(encoding="utf-8"))
        if old["source_fingerprint"] != manifest["source_fingerprint"] or old["preparation_config"] != manifest["preparation_config"]:
            raise ValueError("Frozen source/split contract changed. Use a new output version, not silent overwrite.")
    candidates = [r for r in manifest["reps"] if r["candidate"]]
    cache, sequences, fixtures = {}, [], []
    fixture_counts = Counter()
    for row in candidates:
        if row["file"] not in cache:
            cache[row["file"]] = json.loads((raw_root/row["file"]).read_text(encoding="utf-8-sig"))
        rep = next(rep for rep in cache[row["file"]]["reps"] if rep["rep_id"] == row["rep_id"])
        sequence = resample_rep(rep["frames"])
        sequences.append(sequence)
        if row["split"] == "development" and fixture_counts[row["label"]] < 2:
            fixture_counts[row["label"]] += 1
            ts, angles = frame_arrays(rep["frames"])
            fixtures.append({"rep_key": row["rep_key"], "file": row["file"], "label": row["label"],
                             "timestamps_ms": ts.astype(np.int64).tolist(), "angles": angles.tolist(),
                             "interpolated": sequence.tolist()})
    output_root.mkdir(parents=True, exist_ok=True)
    np.savez_compressed(output_root/"sequences.npz", X=np.stack(sequences),
                        y=np.asarray([r["label"] for r in candidates]),
                        session=np.asarray([r["session_sha256"] for r in candidates]),
                        rep_key=np.asarray([r["rep_key"] for r in candidates]),
                        split=np.asarray([r["split"] for r in candidates]))
    write_json(manifest_path, manifest)
    write_json(output_root/"feature_contract.json", CONTRACT)
    write_json(output_root/"reference_reps.json", {"contract": CONTRACT, "fixtures": fixtures})
    write_json(output_root/"review_queue.json", [r for r in candidates if r["review_flags"]])
    return manifest
