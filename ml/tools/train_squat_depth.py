"""Fit a frozen scalar squat model, or evaluate the reserved test once frozen."""
from __future__ import annotations

import argparse
import json
from pathlib import Path
import sys
import numpy as np
import sklearn

ML = Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ML / "src"))
from repai_squat.training import assert_split_integrity, fit_parameters, evaluate, grouped_validation
from prepare_squat_videos import digest,write


def audited_rows(path, review_path):
    audit=json.loads(path.read_text())
    review=json.loads(review_path.read_text())
    if audit["partial_diagnostic"] or audit["missing_recordings"]:
        raise ValueError("Cannot fit/evaluate an incomplete extraction.")
    if review["feature_audit_sha256"] != digest(path):
        raise ValueError("Visual review does not match the feature audit.")
    required={c["recording"]["id"] for c in audit["recordings"]}
    if set(review["reviewed_recordings"]) != required:
        raise ValueError("Every recording needs a recorded visual label-consistency review.")
    excluded=set(review["excluded_rep_keys"])
    if not excluded <= {r["rep_key"] for r in audit["reps"]}:
        raise ValueError("Unknown excluded physical-cycle key.")
    rows=[]
    for r in audit["reps"]:
        copy=dict(r)
        if r["rep_key"] in excluded:
            copy.update(eligible=False,feature=None,reasons=r["reasons"]+["visual_label_uncertain"])
        rows.append(copy)
    assert_split_integrity(rows)
    return audit,rows


def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("mode",choices=["fit","test"])
    parser.add_argument("--root",type=Path,default=ML/"data/squat/v1")
    args=parser.parse_args()
    root=args.root
    model_path=root/"model/frozen-model.json"
    cfg=json.loads((ML/"config/squat_depth_v1.json").read_text())
    manifest=json.loads((root/"manifest.json").read_text())
    if digest(ML/"config/squat_depth_v1.json") != manifest["config_sha256"]:
        raise ValueError("Experiment configuration changed.")
    if args.mode=="fit":
        if model_path.exists():
            raise ValueError("A model is already frozen. Preserve it and version any new experiment separately.")
        audit,rows=audited_rows(root/"features_development.json",root/"label-review-development.json")
        if any(r["split"]=="test" for r in rows):
            raise ValueError("Final-test data entered fitting inputs.")
        fitting=[r for r in rows if r["split"]=="train" and r["eligible"]]
        for target in (0,1):
            if len({r["source_sha256"] for r in fitting if r["target"]==target})<5:
                raise ValueError("Too few quality-approved independent recordings in a fitting class.")
        model=fit_parameters(fitting,cfg["model"])
        baseline=float(np.mean([np.median([r["feature"] for r in fitting if r["target"]==label]) for label in (0,1)]))
        artifact={"schema_version":"squat-depth-linear-v1","model_id":"trainer-reference-depth-v1",
            "feature":cfg["feature"],"positive_label":"shallow_depth","negative_label":"trainer_reference_depth",
            "parameters":model,"policy_score_margin":cfg["policy_score_margin"],
            "score_is_calibrated_confidence":False,"baseline_boundary":baseline,
            "experiment_config_sha256":manifest["config_sha256"],
            "manifest_sha256":digest(root/"manifest.json"),
            "development_audit_sha256":digest(root/"features_development.json"),
            "label_review_sha256":digest(root/"label-review-development.json"),
            "observer_source_sha256":audit["observer_source_sha256"],
            "feature_source_sha256":audit["feature_source_sha256"],
            "observer_config_sha256":audit["observer_config_sha256"],
            "pose_model_sha256":manifest["pose_model_sha256"],
            "fitting_recordings":sorted({r["recording_id"] for r in fitting}),
            "fitting_rep_keys":[r["rep_key"] for r in fitting],
            "training_source_sha256":sorted({r["source_sha256"] for r in fitting}),
            "training_participants":sorted({r["participant"] for r in fitting}),
            "fitting_label_scope":"owner/trainer-intended depth folder labels; assistant visual consistency screen, not independent clinical ground truth",
            "fitting_code_sha256":digest(Path(__file__)),
            "sklearn_version":sklearn.__version__,"deployable":False,
            "deployment_pending":["Android feature/streaming parity","fixed-view live phone test","new-person evaluation"],
            "final_test_evaluated":False}
        development={"training_group_cross_validation":grouped_validation(fitting,cfg["model"]),
            "training":evaluate([r for r in rows if r["split"]=="train"],model,cfg["policy_score_margin"],baseline),
            "validation":evaluate([r for r in rows if r["split"]=="validation"],model,cfg["policy_score_margin"],baseline),
            "counter_and_coverage_audit":audit["recordings"],
            "test_recordings_used":False}
        write(root/"model/development-evaluation.json",development)
        write(model_path,artifact)
        print(json.dumps({"fitting_reps":len(fitting),"parameters":model,
            "validation":development["validation"]["raw_binary_metrics_on_quality_eligible_cycles"]},indent=2))
    else:
        if not model_path.is_file():raise ValueError("Freeze the trained model before evaluating test data.")
        test_report=root/"model/final-test-evaluation.json"
        if test_report.exists():raise ValueError("Final test was already evaluated; do not tune and re-score this test as untouched.")
        artifact=json.loads(model_path.read_text())
        audit,rows=audited_rows(root/"features_test.json",root/"label-review-test.json")
        if any(r["split"]!="test" for r in rows):raise ValueError("Mixed test membership.")
        if set(artifact["training_source_sha256"]) & {r["source_sha256"] for r in rows}:
            raise ValueError("Test recording leaked into fitting.")
        if (artifact["manifest_sha256"]!=digest(root/"manifest.json") or
            artifact["observer_config_sha256"]!=audit["observer_config_sha256"] or
            artifact["observer_source_sha256"]!=audit["observer_source_sha256"] or
            artifact["feature_source_sha256"]!=audit["feature_source_sha256"]):
            raise ValueError("Frozen model provenance changed before testing.")
        result=evaluate(rows,artifact["parameters"],artifact["policy_score_margin"],artifact["baseline_boundary"])
        result.update(model_sha256=digest(model_path),test_feature_audit_sha256=digest(root/"features_test.json"),
            test_label_review_sha256=digest(root/"label-review-test.json"),
            counter_and_coverage_audit=audit["recordings"],
            expected_physical_reps_owner_stated=sum(c["expected_physical_reps"] for c in audit["recordings"]),
            scope="Same trainer, separate whole videos; not unseen-person or phone accuracy.")
        write(test_report,result)
        print(json.dumps({k:v for k,v in result.items() if k not in ("predictions","counter_and_coverage_audit")},indent=2))


if __name__=="__main__":main()
