"""Prepare a separate uneven-press dataset from approved real pose observations."""
from __future__ import annotations

from collections import Counter
import hashlib
import json
from pathlib import Path
import sys

ML=Path(__file__).resolve().parents[1]
PROJECT=ML.parent
ROOT=PROJECT.parents[1]
sys.path.insert(0,str(ML/"src"))
from repai_press.uneven import FEATURE_NAMES, cycle_features
from repai_press.training import check_rows

CONFIG=ML/"config/shoulder_uneven_v1.json"
OUT=ML/"data/shoulder_press/uneven_v1"


def read(path):
    return json.loads(Path(path).read_text(encoding="utf-8-sig"))


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def write(path,value):
    path.parent.mkdir(parents=True,exist_ok=True)
    pending=path.with_suffix(path.suffix+".pending")
    pending.write_text(json.dumps(value,indent=2,allow_nan=False)+"\n",encoding="utf-8")
    pending.replace(path)


def main():
    config=read(CONFIG)
    intake=ROOT/config["intake_root"]
    scope=read(intake/"intake/scope-and-roles.json")
    review=read(intake/"intake/VISUAL_REVIEW.json")
    assert review["classifier_fitted"] is False
    allowed={f"{number}.MOV" for number in config["positive_allowed_file_numbers"]}
    assert set(scope["allowed_files"])==allowed==set(review["recordings_reviewed"])
    assert scope["roles_frozen_before_pose_feature_review"]
    positive_inventory={row["relative_path"]:row for row in read(intake/"intake/inventory.json")["records"]}
    positive_roles={row["file"]:row["role"] for row in scope["roles"]}
    controls=read(intake/"controls/accepted-original-records.json")
    records=[]
    for name in sorted(allowed,key=lambda name:int(Path(name).stem)):
        row=positive_inventory[name]
        records.append({"id":row["id"],"relative_path":"Unevenpress/"+name,
                        "source_sha256":row["sha256"],"split":positive_roles[name],"label_id":1,
                        "pose_cache":str(intake/"intake/poses"/(row["id"]+".json")),
                        "replay":str(intake/"counter-replays"/(row["id"]+"__source_samples.json")),
                        "candidates":str(intake/"intake/audit-candidate-summaries.json")})
    for row in controls:
        records.append({"id":row["id"],"relative_path":row["relative_path"],
                        "source_sha256":row["sha256"],"split":row["split"],"label_id":0,
                        "pose_cache":str(intake/"controls/poses"/(row["id"]+".json")),
                        "replay":str(intake/"control-counter-replays"/(row["id"]+"__source_samples.json")),
                        "candidates":str(intake/"controls/audit-candidate-summaries.json")})
    assert len({row["source_sha256"] for row in records})==len(records)
    protected={str(path):digest(path) for path in (PROJECT/"android/app/src/main/assets").glob("*.json")}
    all_rows=[]
    summaries=[]
    excluded=[]
    for record in records:
        cache=read(record["pose_cache"])
        assert cache["source_sha256"]==record["source_sha256"]
        assert cache["pose_model_sha256"]==digest(PROJECT/"android/app/src/main/assets/pose_landmarker_lite.task")
        replay=read(record["replay"])
        candidates=next(row for row in read(record["candidates"])["recordings"] if row["id"]==record["id"])["peaks"]
        complete=[event for event in replay["events"] if event["status"]=="COMPLETED"][:config["maximum_working_reps"]]
        reps=[]
        for number,event in enumerate(complete,1):
            feature=cycle_features(cache["frames"],event["startMs"],event["endMs"],
                                   config["minimum_joint_confidence"],config["maximum_reliable_gap_ms"])
            matched=[peak for peak in candidates if event["startMs"]<=round(peak["time_s"]*1000)<=event["endMs"]]
            if len(matched)!=1:
                feature={"eligible":False,"reasons":["cycle_annotation_conflict"],"values":None,
                         "samples":feature["samples"]}
            rep={"rep_index":number,"motion":event,"feature":feature,
                 "label_id":record["label_id"],"label_source":"owner recording intention plus visual form/cycle review"}
            reps.append(rep)
            if feature["eligible"]:
                all_rows.append({"recording_id":record["id"],"source_sha256":record["source_sha256"],
                    "split":record["split"],"participant_id":config["participant_id"],"rep_index":number,
                    "label_id":record["label_id"],"start_ms":event["startMs"],"end_ms":event["endMs"],
                    **feature["values"]})
            else:excluded.append({"recording":record["relative_path"],"rep":number,"reasons":feature["reasons"]})
        write(OUT/"recordings"/(record["id"]+".json"),{"schema_version":"shoulder-uneven-recording-v1",
            "recording":record,"pose_cache_sha256":digest(record["pose_cache"]),
            "replay_sha256":digest(record["replay"]),"reps":reps})
        summaries.append({"recording":record["relative_path"],"split":record["split"],"label_id":record["label_id"],
                          "observed_completed_working_cycles":len(complete),"eligible":sum(rep["feature"]["eligible"] for rep in reps),
                          "intended_count":8,"interrupted_or_incomplete_cycles":sum(event["status"]!="COMPLETED" for event in replay["events"])})
    check_rows(all_rows)
    write(OUT/"features.json",{"schema_version":"shoulder-uneven-feature-table-v1","feature_names":list(FEATURE_NAMES),"rows":all_rows})
    write(OUT/"manifest.json",{"schema_version":"shoulder-uneven-manifest-v1","recordings":records,
        "participant_count":1,"scope":config["evaluation_scope"],"positive_intake_sha256":digest(intake/"intake/scope-and-roles.json"),
        "visual_review_sha256":digest(intake/"intake/VISUAL_REVIEW.json"),"config_sha256":digest(CONFIG),
        "feature_implementation_sha256":digest(ML/"src/repai_press/uneven.py")})
    assert all(digest(path)==fingerprint for path,fingerprint in protected.items())
    counts={split:{str(label):sum(row["split"]==split and row["label_id"]==label for row in all_rows) for label in (0,1)}
            for split in ("train","validation","test")}
    receipt={"status":"prepared_from_real_observed_cycles_ready_for_classifier_comparison",
        "records":summaries,"eligible_rows":len(all_rows),"split_counts":counts,"excluded_cycles":excluded,
        "features_sha256":digest(OUT/"features.json"),"manifest_sha256":digest(OUT/"manifest.json"),
        "existing_app_models_unchanged":True,"report_changed":False,"classifier_fitted":False}
    write(OUT/"preparation-receipt.json",receipt)
    print(json.dumps({"eligible_rows":len(all_rows),"split_counts":counts,"excluded_cycles":excluded},indent=2))


if __name__=="__main__":main()
