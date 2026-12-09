"""Freeze a phone-validation bundle from original-data-trained thigh parameters.

Phone support samples supply an inference-time target, never fitted weights.
"""
from pathlib import Path
import hashlib
import json

PROJECT=Path(__file__).resolve().parents[2]
DATA=PROJECT/'ml/data/squat'


def read(path):return json.loads(path.read_text())
def sha(path):return hashlib.sha256(path.read_bytes()).hexdigest()


def main():
    frozen=DATA/'v1/model/frozen-model.json'
    assert sha(frozen)=='60ab40012a9d57e26386e2d9e172807252f16e17a8e5922e22a356cd72bd6d40'
    source=DATA/'v2-development/candidate-parameters.json'
    p=read(source)['bottom_thigh_only']
    investigation=read(DATA/'v2-development/reference-alignment-investigation.json')
    center=investigation['training_reference_center']
    scalar=lambda mean:{'mean':mean,'scale':p['scale'][0],'coefficient':p['coefficient'][0],'intercept':p['intercept']}
    bundle={'schema':'squat-reference-depth-phone-v1','id':'trainer-thigh-reference-aligned-v1',
        'mode':'phone_validation_preview','feature':'selected_leg_bottom_thigh_median_relative_to_two_reference_reps',
        'source_v1_model_sha256':sha(frozen),'source_head_bundle_sha256':sha(source),
        'source_development_config_sha256':sha(PROJECT/'ml/config/squat_depth_v2_development.json'),
        'absolute_thigh_parameters':scalar(p['mean'][0]),'relative_parameters':scalar(p['mean'][0]-center),
        'training_reference_center':center,'score_margin':.8,'score_is_calibrated_confidence':False,
        'reference':{'accepted_reps_required':2,'minimum_endpoint_knee_degrees':150.,
            'maximum_feature_difference':.2,'lost_tracking_timeout_ms':2000,
            'reference_checks_certify_technique':False,'same_person_fixed_camera_required':True,
            'working_reps_exclude_setup':True},
        'quality':read(PROJECT/'ml/config/squat_depth_v1.json')['quality'],
        'training_people':1,'training_windows':91,'new_person_validated':False,
        'scope':'Target-depth adherence after two user-declared complete reference reps. Quality/model checks do not certify reference technique. Uncertain depth remains unassessed.'}
    data=(json.dumps(bundle,indent=2)+'\n').encode()
    output=DATA/'reference-v1/frozen-phone-bundle.json';output.parent.mkdir(exist_ok=True)
    if output.exists():assert output.read_bytes()==data,'Preserve existing frozen reference bundle'
    else:output.write_bytes(data)
    for target in (PROJECT/'android/app/src/main/assets/squat_reference_depth_v1.json',
                   PROJECT/'android/app/src/test/resources/squat_reference_depth_v1.json'):
        if target.exists():assert target.read_bytes()==data,'Reference asset changed'
        else:target.write_bytes(data)
    print(json.dumps({'asset_sha256':hashlib.sha256(data).hexdigest(),'relative_parameters':bundle['relative_parameters'],
        'reference':bundle['reference'],'source_head_bundle_sha256':bundle['source_head_bundle_sha256']},indent=2))


if __name__=='__main__':main()
