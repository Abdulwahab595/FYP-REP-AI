"""Small, video-grouped depth experiment. Test recordings are never model inputs."""
from __future__ import annotations

from collections import Counter
import math
import warnings
import numpy as np
from sklearn.exceptions import ConvergenceWarning
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, confusion_matrix, f1_score, precision_score, recall_score
from sklearn.model_selection import StratifiedGroupKFold
from sklearn.preprocessing import StandardScaler

from .features import score_parameters, sigmoid


def assert_split_integrity(rows):
    sources, keys, recording_sources, source_ids = {}, set(), {}, {}
    for row in rows:
        if row["rep_key"] in keys:
            raise ValueError("Duplicate physical-cycle key.")
        keys.add(row["rep_key"])
        sha, split = row["source_sha256"], row["split"]
        if sha in sources and sources[sha] != split:
            raise ValueError("An original recording appears in multiple splits.")
        sources[sha] = split
        if sha in source_ids and source_ids[sha] != row["recording_id"]:
            raise ValueError("Same source appears under multiple recording identifiers.")
        source_ids[sha] = row["recording_id"]
        if row["recording_id"] in recording_sources and recording_sources[row["recording_id"]] != sha:
            raise ValueError("Recording identity changed.")
        recording_sources[row["recording_id"]] = sha


def sample_weights(rows):
    counts = Counter(r["source_sha256"] for r in rows)
    # Each original recording contributes the same total weight.
    return np.array([len(rows)/(len(counts)*counts[r["source_sha256"]]) for r in rows])


def fit_parameters(rows, config):
    if not rows or any(not r["eligible"] or r["feature"] is None for r in rows):
        raise ValueError("Fit accepts only quality-eligible observations.")
    assert_split_integrity(rows)
    if any(r["split"] != "train" for r in rows):
        raise ValueError("Only the fitting partition may train parameters.")
    X = np.array([[r["feature"]] for r in rows], dtype=float)
    y = np.array([r["target"] for r in rows])
    if set(y) != {0,1}:
        raise ValueError("Both depth labels are required.")
    weights = sample_weights(rows)
    scaler = StandardScaler().fit(X, sample_weight=weights)
    if scaler.scale_[0] <= 0:
        raise ValueError("No usable feature variation.")
    model = LogisticRegression(C=config["C"], class_weight=config["class_weight"],
        max_iter=config["max_iter"], random_state=20261206)
    with warnings.catch_warnings():
        warnings.simplefilter("error", ConvergenceWarning)
        model.fit(scaler.transform(X), y, sample_weight=weights)
    artifact = {"mean":float(scaler.mean_[0]), "scale":float(scaler.scale_[0]),
        "coefficient":float(model.coef_[0,0]), "intercept":float(model.intercept_[0])}
    if artifact["coefficient"] <= 0:
        raise ValueError("Learned direction contradicts the declared depth feature.")
    # Independent scalar export checks across the complete angle domain.
    probe = np.linspace(0,180,1801)
    expected = model.decision_function(scaler.transform(probe[:,None]))
    actual = np.array([score_parameters(artifact,float(x)) for x in probe])
    if np.max(np.abs(expected-actual)) > 1e-10:
        raise ValueError("Exported scalar arithmetic diverges from estimator.")
    artifact["estimator_export_maximum_logit_delta"] = float(np.max(np.abs(expected-actual)))
    artifact["diagnostic_zero_logit_knee_feature"] = artifact["mean"] - artifact["scale"]*artifact["intercept"]/artifact["coefficient"]
    artifact["boundary_is_anatomical_recommendation"] = False
    return artifact


def binary_metrics(targets, predictions):
    if not len(targets):
        return None
    return {"n":len(targets), "confusion_matrix_order":["reference_depth", "shallow"],
        "class_support":{"reference_depth":int(sum(t==0 for t in targets)),"shallow":int(sum(t==1 for t in targets))},
        "two_class_evaluation_possible":set(targets)=={0,1},
        "confusion_matrix":confusion_matrix(targets,predictions,labels=[0,1]).tolist(),
        "accuracy":float(accuracy_score(targets,predictions)),
        "shallow_precision":float(precision_score(targets,predictions,zero_division=0)),
        "shallow_recall":float(recall_score(targets,predictions,zero_division=0)),
        "shallow_f1":float(f1_score(targets,predictions,zero_division=0)),
        "macro_f1":float(f1_score(targets,predictions,labels=[0,1],average="macro",zero_division=0))}


def evaluate(rows, artifact, margin=.8, baseline=None):
    predictions = []
    raw_targets, raw_predictions, assessed_targets, assessed_predictions = [], [], [], []
    exclusions = Counter()
    for row in rows:
        predicted = {"rep_key":row["rep_key"],"recording_id":row["recording_id"],
            "target":row["target"],"eligible":row["eligible"],"feature":row["feature"],
            "policy_state":"UNKNOWN", "raw_prediction":None, "uncalibrated_score":None,
            "reasons":row["reasons"]}
        if row["eligible"]:
            score = sigmoid(score_parameters(artifact,row["feature"]))
            raw = int(score >= .5)
            predicted.update(raw_prediction=raw, uncalibrated_score=score,
                policy_state="SHALLOW" if score >= margin else "REFERENCE_DEPTH" if score <= 1-margin else "UNKNOWN")
            if baseline is not None:
                predicted["baseline_prediction"] = int(row["feature"] >= baseline)
            raw_targets.append(row["target"]);raw_predictions.append(raw)
            if predicted["policy_state"] != "UNKNOWN":
                assessed_targets.append(row["target"]);assessed_predictions.append(raw)
            else:
                exclusions["model_margin_uncertain"] += 1
        else:
            exclusions.update(row["reasons"])
        predictions.append(predicted)
    coverage = len(assessed_targets)/len(rows) if rows else 0
    result = {"observed_complete_cycles":len(rows), "quality_eligible_cycles":len(raw_targets),
        "policy_assessed_cycles":len(assessed_targets),"policy_unassessed_cycles":len(rows)-len(assessed_targets),
        "policy_coverage_among_observed_cycles":coverage,
        "raw_binary_metrics_on_quality_eligible_cycles":binary_metrics(raw_targets,raw_predictions),
        "selective_metrics_on_policy_assessed_cycles":binary_metrics(assessed_targets,assessed_predictions),
        "unassessed_reasons":dict(exclusions),"predictions":predictions}
    if baseline is not None:
        selected = [p for p in predictions if p["eligible"]]
        result["training_median_baseline_metrics"] = binary_metrics(
            [p["target"] for p in selected],[p["baseline_prediction"] for p in selected])
    return result


def grouped_validation(rows, config):
    """Fit scaling and parameters independently within each whole-video fold."""
    splitter = StratifiedGroupKFold(n_splits=3,shuffle=True,random_state=20261206)
    y = np.array([r["target"] for r in rows])
    groups = np.array([r["source_sha256"] for r in rows])
    folds = []
    for index, (fit, check) in enumerate(splitter.split(np.zeros(len(rows)),y,groups),1):
        training = [rows[i] for i in fit]
        validation = [rows[i] for i in check]
        if {r["source_sha256"] for r in training} & {r["source_sha256"] for r in validation}:
            raise ValueError("Video leakage within cross-validation.")
        model = fit_parameters(training,config)
        result = evaluate(validation,model)
        folds.append({"fold":index,"fitting_recordings":sorted({r["recording_id"] for r in training}),
            "validation_recordings":sorted({r["recording_id"] for r in validation}),
            "metrics":result["raw_binary_metrics_on_quality_eligible_cycles"]})
    return {"split_unit":"original_video_sha256", "folds":folds,
        "mean_macro_f1":float(np.mean([f["metrics"]["macro_f1"] for f in folds])),
        "scope":"same participant only; not new-person performance"}
