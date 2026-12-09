from pathlib import Path
import json
import shutil
import numpy as np
import pytest

from repai_curl.arm_audit import audit_arms
from repai_curl.dataset import build_manifest, prepare
from repai_curl.preprocessing import FEATURES,LABELS


@pytest.fixture
def raw(tmp_path):
    root=tmp_path/"raw";root.mkdir()
    for label_index,label in enumerate(LABELS):
        for session_index in range(3):
            start=1_000_000 + label_index*100_000 + session_index*10_000
            reps=[]
            for rid in (1,2):
                fs=[{"frame_id":(rid-1)*3+j,"timestamp":start+rid*1000+j*100,
                     "features":dict(zip(FEATURES,[140-j*35,130-j*30,20+j*12,30+j*10]))} for j in range(3)]
                reps.append({"rep_id":rid,"frame_count":3,"frames":fs})
            obj={"session_id":str(start),"user_id":"user_01","exercise":"bicep_curl","label":label,"fps":30,"reps":reps}
            filename=f"{label}_{session_index}"+("json" if label_index==0 and session_index==0 else ".json")
            (root/filename).write_text(json.dumps(obj))
    return root


def test_valid_extensionless_session_and_duplicates_are_handled(raw):
    original=next(raw.glob("correct_0json"))
    shutil.copy2(original,raw/"zz_duplicate.json")
    manifest=build_manifest(raw,calibration_per_class=1)
    assert manifest["summary"]["source_sessions"]==10
    assert manifest["summary"]["candidate_sessions"]==9
    assert manifest["summary"]["candidate_reps"]==18
    assert manifest["summary"]["duplicate_files"]==1


def test_complete_sessions_remain_together_and_split_is_reproducible(raw):
    first=build_manifest(raw,calibration_per_class=1)
    second=build_manifest(raw,calibration_per_class=1)
    assert first==second
    groups={}
    for row in first["reps"]:
        groups.setdefault(row["session_sha256"],set()).add(row["split"])
    assert all(len(splits)==1 for splits in groups.values())
    assert first["summary"]["splits"]["calibration"]["classes"]=={label:2 for label in LABELS}
    assert all(s["participant_id"]=="participant_001" for s in first["sessions"])
    assert all(r["active_arm"] is None and not r["training_ready"] for r in first["reps"])


def test_copy_with_changed_metadata_cannot_leak_identical_rep_frames(raw):
    original=next(raw.glob("correct_0json"))
    obj=json.loads(original.read_text());obj["session_id"]="renamed-session"
    (raw/"zz_changed_metadata.json").write_text(json.dumps(obj))
    with pytest.raises(ValueError,match="Repeated exact frame sequence"):
        build_manifest(raw,calibration_per_class=1)


def test_changed_frozen_snapshot_requires_a_new_version(raw,tmp_path):
    out=tmp_path/"prepared"
    prepare(raw,out,calibration_per_class=1)
    original=next(raw.glob("correct_0json"))
    original.write_text(original.read_text()+"\n")
    with pytest.raises(ValueError,match="Frozen source/split contract changed"):
        prepare(raw,out,calibration_per_class=1)


def test_outputs_and_fixtures_are_aligned(raw,tmp_path):
    out=tmp_path/"prepared"
    manifest=prepare(raw,out,calibration_per_class=1)
    with np.load(out/"sequences.npz",allow_pickle=False) as arrays:
        assert arrays["X"].shape==(18,32,4)
        assert len(set(arrays["rep_key"]))==18
        assert set(arrays["session"][arrays["split"]=="development"]).isdisjoint(set(arrays["session"][arrays["split"]=="calibration"]))
    fixtures=json.loads((out/"reference_reps.json").read_text())["fixtures"]
    assert len(fixtures)==6
    assert {r["label"] for r in fixtures}==set(LABELS)


def test_arm_audit_does_not_infer_physical_side_or_overwrite_human_review(raw,tmp_path):
    out=tmp_path/"prepared"
    manifest=prepare(raw,out,calibration_per_class=1)
    audit=audit_arms(raw,manifest,out)
    assert all(row["physical_active_arm"] is None for row in audit["reps"])
    assert audit["trace_pattern_counts"]["both_saved_traces_change_substantially"]==18
    path=out/"active_arm_review.json";review=json.loads(path.read_text())
    review[0].update(active_arm="right",evidence="human-reviewed source video",status="reviewed")
    path.write_text(json.dumps(review))
    audit_arms(raw,manifest,out)
    assert json.loads(path.read_text())[0]["active_arm"]=="right"
