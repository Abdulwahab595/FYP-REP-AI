"""Fit/select on development groups, seal the model, then score reserved groups separately."""
from __future__ import annotations

import os
for key in ("OMP_NUM_THREADS","OPENBLAS_NUM_THREADS","MKL_NUM_THREADS"):
    os.environ[key]="1"

import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import sys

import numpy as np
import sklearn
from sklearn.metrics import accuracy_score, confusion_matrix, f1_score, precision_score, recall_score
from sklearn.model_selection import StratifiedGroupKFold

ML=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ML/"src"))
from repai_press.training import check_rows, fit, matrix, predict, recording_weights, exported_score
from repai_press.uneven import FEATURE_NAMES
from repai_press.uneven_scoring import margin_state

CONFIG=ML/"config/shoulder_uneven_v1.json"
DATA=ML/"data/shoulder_press/uneven_v1"
OUT=ML/"models/shoulder_uneven/v1"


def read(path):return json.loads(Path(path).read_text(encoding="utf-8-sig"))
def digest(path):return hashlib.sha256(Path(path).read_bytes()).hexdigest()
def write(path,value):
    path.parent.mkdir(parents=True,exist_ok=True)
    pending=path.with_suffix(path.suffix+".pending")
    pending.write_text(json.dumps(value,indent=2,allow_nan=False)+"\n",encoding="utf-8")
    pending.replace(path)


def fingerprints():
    paths=[CONFIG,DATA/"features.json",DATA/"manifest.json",DATA/"preparation-receipt.json",
           ML/"src/repai_press/uneven.py",ML/"src/repai_press/uneven_scoring.py",ML/"src/repai_press/preparation.py",
           ML/"src/repai_press/training.py",Path(__file__)]
    return {str(path.relative_to(ML)):digest(path) for path in paths}


def measured(rows,predictions):
    assert len(rows)==len(predictions) and rows
    truth=np.array([row["label_id"] for row in rows])
    pp=np.asarray(predictions,dtype=int)
    weight=recording_weights(rows,balance_classes=False)
    return {"examples":len(rows),"recordings":len({row["source_sha256"] for row in rows}),
        "positive_class":"uneven_press","confusion_matrix_labels":["no_uneven_press","uneven_press"],
        "confusion_matrix_rows":"intended_label","confusion_matrix_columns":"prediction",
        "confusion_matrix":confusion_matrix(truth,pp,labels=[0,1]).tolist(),
        "accuracy":float(accuracy_score(truth,pp)),"uneven_precision":float(precision_score(truth,pp,zero_division=0)),
        "uneven_recall":float(recall_score(truth,pp,zero_division=0)),"uneven_f1":float(f1_score(truth,pp,zero_division=0)),
        "macro_f1":float(f1_score(truth,pp,labels=[0,1],average="macro",zero_division=0)),
        "recording_balanced_macro_f1":float(f1_score(truth,pp,labels=[0,1],average="macro",sample_weight=weight,zero_division=0)),
        "false_corrections":int(((truth==0)&(pp==1)).sum()),"missed_uneven":int(((truth==1)&(pp==0)).sum()),
        "negative_examples":int((truth==0).sum())}


def grouped(rows,candidate,config):
    y=np.array([row["label_id"] for row in rows])
    groups=np.array([row["source_sha256"] for row in rows])
    splitter=StratifiedGroupKFold(config["cross_validation_folds"],shuffle=True,random_state=config["seed"])
    output=np.full(len(rows),-1)
    folds=[]
    for number,(a,b) in enumerate(splitter.split(np.zeros(len(rows)),y,groups),1):
        fitting=[rows[i] for i in a];checking=[rows[i] for i in b]
        assert not {row["source_sha256"] for row in fitting}&{row["source_sha256"] for row in checking}
        model=fit(fitting,candidate,config["seed"])
        pp=predict(model,checking);output[b]=pp
        folds.append({"fold":number,"fitting_recordings":model["fit_records"],
                      "checking_recordings":sorted({row["recording_id"] for row in checking}),"metrics":measured(checking,pp)})
    assert (output>=0).all()
    return {"folds":folds,"pooled_oof_metrics":measured(rows,output.tolist())}


def export(model):
    return {"model_type":"standardized_binary_logistic_regression",
        "feature_names":model["candidate"]["features"],"means":model["scaler"].mean_.tolist(),
        "scales":model["scaler"].scale_.tolist(),"coefficients":model["estimator"].coef_[0].tolist(),
        "intercept":float(model["estimator"].intercept_[0]),"classes":["no_uneven_press","uneven_press"],
        "positive_class":"uneven_press","score_interpretation":"uncalibrated_error_score"}


def margin(rows,artifact,config):
    scores=[exported_score(artifact,[row[name] for name in artifact["feature_names"]]) for row in rows]
    states=[margin_state(score,config["uncertainty_score_lower"],config["uncertainty_score_upper"]) for score in scores]
    indices=[i for i,state in enumerate(states) if state!="UNKNOWN"]
    predictions=[int(scores[i]>=config["binary_score_threshold"]) for i in indices]
    return {"assessed":len(indices),"unassessed":len(rows)-len(indices),"coverage":len(indices)/len(rows),
            "assessed_metrics":measured([rows[i] for i in indices],predictions) if indices else None},scores,states


def inputs():
    config=read(CONFIG);receipt=read(DATA/"preparation-receipt.json")
    assert receipt["status"]=="prepared_from_real_observed_cycles_ready_for_classifier_comparison"
    assert receipt["features_sha256"]==digest(DATA/"features.json")
    assert receipt["manifest_sha256"]==digest(DATA/"manifest.json")
    rows=read(DATA/"features.json")["rows"]
    check_rows(rows)
    return config,rows


def compare():
    seal_path=OUT/("selection-seal-audited.json" if (OUT/"selection-seal-audited.json").exists() else "selection-seal.json")
    if seal_path.exists():
        seal=read(seal_path)
        assert seal["input_fingerprints"]==fingerprints(),"Version changed fitting inputs instead of rewriting a sealed model."
        assert seal["model_sha256"]==digest(OUT/"shoulder_uneven_model_v1.json")
        print("Existing sealed uneven-press model preserved.");return
    config,rows=inputs()
    train=[row for row in rows if row["split"]=="train"]
    validation=[row for row in rows if row["split"]=="validation"]
    comparisons=[]
    for index,candidate in enumerate(config["candidates"]):
        fitted=fit(train,candidate,config["seed"])
        artifact=export(fitted)
        cv=grouped(train,candidate,config)
        validation_metrics=measured(validation,predict(fitted,validation))
        band,_,_=margin(validation,artifact,config)
        monotone=all(value>=0 for value in artifact["coefficients"]) and any(value>0 for value in artifact["coefficients"])
        screen=config["candidate_screen"]
        passes=(cv["pooled_oof_metrics"]["macro_f1"]>=screen["minimum_training_grouped_cv_macro_f1"] and
                validation_metrics["macro_f1"]>=screen["minimum_validation_macro_f1"] and
                validation_metrics["false_corrections"]/validation_metrics["negative_examples"]<=screen["maximum_validation_control_false_correction_fraction"] and
                band["coverage"]>=screen["minimum_validation_margin_coverage"] and monotone)
        comparisons.append({"candidate":candidate,"preference_index":index,"grouped_cv":cv,
            "validation_metrics":validation_metrics,"validation_margin":band,"monotone":monotone,"passes_screen":passes})
    passing=[row for row in comparisons if row["passes_screen"]]
    def rank(row):return (-round(row["validation_metrics"]["recording_balanced_macro_f1"],12),row["validation_metrics"]["false_corrections"],
                         -round(row["grouped_cv"]["pooled_oof_metrics"]["macro_f1"],12),len(row["candidate"]["features"]),row["preference_index"])
    selected=min(passing,key=rank) if passing else None
    comparison={"status":"selected" if selected else "no_candidate_passed_do_not_deploy","candidates":comparisons,
                "selected_candidate":selected["candidate"]["id"] if selected else None,"test_used_for_selection":False}
    write(OUT/"comparison.json",comparison)
    if selected is None:
        print(json.dumps(comparison,indent=2));return
    fitting=[row for row in rows if row["split"] in ("train","validation")]
    final=fit(fitting,selected["candidate"],config["seed"],allowed_splits=("train","validation"))
    artifact=export(final)
    assert all(value>=0 for value in artifact["coefficients"]) and any(value>0 for value in artifact["coefficients"])
    probes=np.array([[row[name] for name in artifact["feature_names"]] for row in fitting])
    probes=np.vstack([probes,np.linspace(0,180,301)[:,None].repeat(len(artifact["feature_names"]),axis=1)])
    expected=final["estimator"].predict_proba(final["scaler"].transform(probes))[:,1]
    observed=np.array([exported_score(artifact,row) for row in probes])
    delta=float(np.max(np.abs(expected-observed)))
    assert delta<1e-12
    artifact.update(schema_version="shoulder-uneven-model-v1",model_id="shoulder-uneven-press-v1",
        feature_version="bilateral-paired-angle-p90-difference-v1",view="front",participant_count=1,
        fitting_examples=len(fitting),fitting_recordings=final["fit_records"],
        uncertainty_score_lower=config["uncertainty_score_lower"],uncertainty_score_upper=config["uncertainty_score_upper"],
        feature_quality={"minimum_joint_confidence":.6,"minimum_samples":6,"maximum_gap_ms":350,"angle_unit":"degrees","percentile":"linear"},
        evaluation_scope=config["evaluation_scope"],independent_phone_validation_pending=True,
        export_verification={"probes":len(probes),"maximum_score_delta":delta},sklearn_version=sklearn.__version__,numpy_version=np.__version__)
    write(OUT/"shoulder_uneven_model_v1.json",artifact)
    seal={"input_fingerprints":fingerprints(),"model_sha256":digest(OUT/"shoulder_uneven_model_v1.json"),
          "comparison_sha256":digest(OUT/"comparison.json"),"test_scored_before_selection":False}
    write(seal_path,seal)
    print(json.dumps({"selected":comparison["selected_candidate"],"fitting_examples":len(fitting),"export_delta":delta,
                      "validation":selected["validation_metrics"],"validation_margin":selected["validation_margin"]},indent=2))


def evaluate():
    seal=read(OUT/("selection-seal-audited.json" if (OUT/"selection-seal-audited.json").exists() else "selection-seal.json"))
    assert seal["input_fingerprints"]==fingerprints()
    assert seal["model_sha256"]==digest(OUT/"shoulder_uneven_model_v1.json")
    assert seal["comparison_sha256"]==digest(OUT/seal.get("comparison_file","comparison.json"))
    destination=OUT/"test-evaluation-verified.json"
    if destination.exists():
        previous=read(destination);assert previous["model_sha256"]==seal["model_sha256"]
        print(json.dumps(previous,indent=2));return
    config,rows=inputs()
    test=[row for row in rows if row["split"]=="test"]
    artifact=read(OUT/"shoulder_uneven_model_v1.json")
    band,scores,states=margin(test,artifact,config)
    raw=measured(test,[int(score>=config["binary_score_threshold"]) for score in scores])
    screen=config["candidate_screen"]
    passes=(raw["macro_f1"]>=screen["minimum_validation_macro_f1"] and
            raw["false_corrections"]/raw["negative_examples"]<=screen["maximum_validation_control_false_correction_fraction"] and
            band["coverage"]>=screen["minimum_validation_margin_coverage"])
    report={"status":"controlled_recording_holdout_passed_phone_validation_pending" if passes else "holdout_screen_failed_do_not_deploy",
        "model_sha256":seal["model_sha256"],"raw_metrics":raw,"margin":band,"scope":config["evaluation_scope"],
        "evaluation_corrected_after_original_test":(OUT/"test-evaluation.json").exists(),
        "model_weights_or_thresholds_retuned":False,
        "predictions":[{"recording_id":row["recording_id"],"rep_index":row["rep_index"],"intended_label":row["label_id"],
                        "score":score,"state":state} for row,score,state in zip(test,scores,states)]}
    write(destination,report)
    print(json.dumps({k:v for k,v in report.items() if k!="predictions"},indent=2))


if __name__=="__main__":
    parser=argparse.ArgumentParser();parser.add_argument("stage",choices=("compare","evaluate"))
    args=parser.parse_args()
    compare() if args.stage=="compare" else evaluate()
