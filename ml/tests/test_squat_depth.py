import copy
import json
import math
from pathlib import Path

import numpy as np
import pytest

from repai_squat.features import leg_measurement, choose_leg, depth_feature, score_parameters
from repai_squat.training import assert_split_integrity, fit_parameters, sample_weights, evaluate, grouped_validation, binary_metrics

CONFIG = json.loads((Path(__file__).parents[1]/"config/squat_depth_v1.json").read_text())


def frame(time, angle, right_confidence=.2):
    points=[]
    for ids,x,confidence in [([23,25,27],144,.99),([24,26,28],225,right_confidence)]:
        r=math.radians(angle)
        coordinates=[(x,220),(x,320),(x+100*math.sin(r),320-100*math.cos(r))]
        points += [[i,px/360,py/640,0,confidence,confidence] for i,(px,py) in zip(ids,coordinates)]
    return {"time_ms":time,"width":360,"height":640,"landmarks":points}


def cycle():
    angles=[174,170,150,120,95,85,80,85,100,125,150,170,174]
    return [frame(i*100,a) for i,a in enumerate(angles)], {
        "status":"COMPLETED","start_ms":0,"bottom_ms":600,"end_ms":1200}


def rows():
    return [{"rep_key":f'{label}_{group}_{rep}',"recording_id":f'{label}_{group}',
        "source_sha256":f'sha_{label}_{group}',"participant":"one_trainer","split":"train",
        "target":label,"eligible":True,"reasons":[],"feature":float((80 if label==0 else 140)+group+rep)}
        for label in (0,1) for group in range(6) for rep in range(2)]


def test_pixel_angle_and_mirror_geometry_use_no_hidden_leg():
    f=frame(0,100)
    assert leg_measurement(f,"left")["knee_degrees"]==pytest.approx(100)
    assert leg_measurement(f,"right")["issue"]=="leg_not_reliable_for_counting"
    mirrored=copy.deepcopy(f)
    for p in mirrored["landmarks"]:p[1]=1-p[1]
    assert leg_measurement(mirrored,"left")["knee_degrees"]==pytest.approx(100)
    assert choose_leg([f])[0]=="left"


def test_bad_geometry_and_nonfinite_points_do_not_become_a_feature():
    f=frame(0,100);f["landmarks"][0][1]=float("nan")
    assert leg_measurement(f,"left")["knee_degrees"] is None
    f=frame(0,100);f["width"]=0
    assert leg_measurement(f,"left")["issue"]=="invalid_geometry"


def test_feature_uses_observed_bounds_and_not_later_confirmation_frames():
    frames,event=cycle()
    first=depth_feature(frames,event,"left",CONFIG["quality"])
    assert first["eligible"]
    assert first["feature"]==pytest.approx(np.percentile([174,170,150,120,95,85,80,85,100,125,150,170,174],10))
    assert depth_feature(frames+[frame(1300,1),frame(1400,1)],event,"left",CONFIG["quality"])==first
    event["status"]="INCOMPLETE"
    assert depth_feature(frames,event,"left",CONFIG["quality"])["feature"] is None


def test_unreliable_bottom_remains_unassessed():
    frames,event=cycle()
    for f in frames[4:9]:
        for p in f["landmarks"][:3]:p[4]=p[5]=.3
    feature=depth_feature(frames,event,"left",CONFIG["quality"])
    assert not feature["eligible"] and feature["feature"] is None
    assert "bottom_not_reliably_observed" in feature["reasons"]


def test_time_gaps_geometry_changes_and_invalid_order_remain_unassessed():
    frames,event=cycle()
    feature=depth_feature(frames[:2]+frames[8:],event,"left",CONFIG["quality"])
    assert "reliable_tracking_gap" in feature["reasons"]
    changed=copy.deepcopy(frames);changed[3]["width"]=480
    assert depth_feature(changed,event,"left",CONFIG["quality"])["reasons"]==["geometry_changed"]
    repeated=frames[:3]+[frames[2]]+frames[3:]
    assert depth_feature(repeated,event,"left",CONFIG["quality"])["reasons"]==["invalid_observation_times"]


def test_sources_are_grouped_and_copies_cannot_cross_partitions():
    data=rows();assert_split_integrity(data)
    copy_row={**data[0],"rep_key":"copied","recording_id":"copy","split":"test"}
    with pytest.raises(ValueError,match="multiple splits"):
        assert_split_integrity(data+[copy_row])
    copy_row["split"]="train"
    with pytest.raises(ValueError,match="multiple recording identifiers"):
        assert_split_integrity(data+[copy_row])


def test_recordings_have_equal_total_weight_even_with_different_rep_counts():
    data=rows();data=[r for r in data if r["recording_id"]!="0_0"]+[rows()[0]]
    weights=sample_weights(data)
    totals={name:sum(w for r,w in zip(data,weights) if r["recording_id"]==name)
            for name in {r["recording_id"] for r in data}}
    assert max(totals.values())==pytest.approx(min(totals.values()))


def test_model_cannot_fit_validation_rows_and_export_matches_estimator():
    data=rows();model=fit_parameters(data,CONFIG["model"])
    assert model["coefficient"]>0
    assert model["estimator_export_maximum_logit_delta"]<1e-10
    assert score_parameters(model,140)>score_parameters(model,80)
    for r in data:
        if r["recording_id"]=="0_0":r["split"]="validation"
    with pytest.raises(ValueError,match="Only the fitting"):
        fit_parameters(data,CONFIG["model"])


def test_policy_reports_uncertainty_and_coverage_alongside_accuracy():
    data=rows();model=fit_parameters(data,CONFIG["model"])
    data[0]={**data[0],"feature":None,"eligible":False,"reasons":["tracking_gap"]}
    data[1]={**data[1],"feature":model["diagnostic_zero_logit_knee_feature"]}
    result=evaluate(data,model)
    assert result["policy_unassessed_cycles"]>=2
    assert result["policy_coverage_among_observed_cycles"]<1
    assert result["predictions"][0]["raw_prediction"] is None
    assert result["predictions"][1]["policy_state"]=="UNKNOWN"


def test_cross_validation_never_splits_a_recording():
    result=grouped_validation(rows(),CONFIG["model"])
    assert len(result["folds"])==3
    for fold in result["folds"]:
        assert set(fold["fitting_recordings"]).isdisjoint(fold["validation_recordings"])


def test_missing_positive_class_is_explicit_not_reported_as_full_classifier_validation():
    result=binary_metrics([0,0],[0,0])
    assert result["accuracy"]==1
    assert not result["two_class_evaluation_possible"]
    assert result["class_support"]["shallow"]==0
    assert result["macro_f1"]==.5


def test_four_hz_bottom_is_explicitly_unassessed_under_current_training_quality_contract():
    # This protects a known deployment limitation instead of calling sparse input reliable.
    frames=[frame(i*250,a) for i,a in enumerate([174,165,145,110,90,110,145,165,174])]
    event={"status":"COMPLETED","start_ms":0,"bottom_ms":1000,"end_ms":2000}
    result=depth_feature(frames,event,"left",CONFIG["quality"])
    assert result["reliable_samples"]==9
    assert not result["eligible"]
    assert "bottom_not_reliably_observed" in result["reasons"]
