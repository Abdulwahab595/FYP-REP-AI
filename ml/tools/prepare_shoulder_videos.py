"""Freeze recording membership and export real, quality-audited rep JSON.

No classifier is fitted. Existing source videos, apps and reports are read-only.
All original clips have had a quality review: the reserve is recording-disjoint
development evaluation, not a blind test of new users.
"""
from __future__ import annotations

import hashlib
import json
import random
import sys
from collections import Counter
from pathlib import Path

ML = Path(__file__).resolve().parents[1]
PROJECT = ML.parent
ROOT = PROJECT.parents[1]
sys.path.insert(0,str(ML/'src'))
from repai_press.preparation import FEATURE_NAMES, annotate_cycles, cycle_features

CONFIG = ML/'config/shoulder_extension_v1.json'
OUTPUT = ML/'data/shoulder_press/v1'


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def write(path,value):
    path.parent.mkdir(parents=True,exist_ok=True)
    temporary=path.with_suffix(path.suffix+'.pending')
    temporary.write_text(json.dumps(value,indent=2,allow_nan=False)+'\n',encoding='utf8')
    temporary.replace(path)


def freeze(config,audit):
    path=OUTPUT/'manifest.json'
    if path.exists():
        manifest=json.loads(path.read_text())
        assert manifest['config_sha256']==digest(CONFIG),'Version the configuration rather than changing a frozen split.'
        assert manifest['audit_inventory_sha256']==digest(audit/'inventory.json')
        return manifest
    inventory=json.loads((audit/'inventory.json').read_text())
    records=[r for r in inventory['records'] if r['relative_path'] not in config['excluded']]
    assert len(records)==28 and len({r['sha256'] for r in records})==28
    rng=random.Random(config['random_seed'])
    correct=sorted([r for r in records if r['label']=='correct'],key=lambda r:r['relative_path'])
    rng.shuffle(correct)
    for i,row in enumerate(correct):
        row['split']='test' if i<3 else 'validation' if i<6 else 'train'
    # Preserve some incorrect examples in the same broad setting as the correct
    # recordings in every split; membership never depends on model predictions.
    incorrect=[r for r in records if r['label']=='incomplete_range']
    black=[r for r in incorrect if int(Path(r['relative_path']).stem)>=28]
    wood=[r for r in incorrect if int(Path(r['relative_path']).stem)<28]
    rng.shuffle(black);rng.shuffle(wood)
    for i,row in enumerate(black):
        row['split']='test' if i==0 else 'validation' if i==1 else 'train'
    for i,row in enumerate(wood):
        row['split']='test' if i<2 else 'validation' if i<4 else 'train'
    for row in records:
        row.update(participant_id=config['participant_id'],view=config['view'],
                   label_id=int(row['label']!='correct'),
                   intended_label='correct' if row['label']=='correct' else config['issue'],
                   expected_repetitions=8,expected_count_source='owner_intended_count_not_forced',
                   label_provenance='collection_folder_and_owner_confirmed_target_mistake',
                   setting='wood_wall' if row['label']=='incomplete_range' and int(Path(row['relative_path']).stem)<28 else 'black_wall')
    for label,counts in (('correct',config['correct_recordings']),('incomplete_range',config['incomplete_recordings'])):
        assert dict(Counter(r['split'] for r in records if r['label']==label))==counts
    manifest={
        'schema_version':'shoulder-recording-manifest-v1','source_root':config['source_root'],
        'config_sha256':digest(CONFIG),'audit_inventory_sha256':digest(audit/'inventory.json'),
        'geometry_implementation_sha256':digest(ML/'src/repai_press/preparation.py'),
        'split_unit':'whole_original_recording_and_source_sha256','participant_count':1,
        'scope':'recording-disjoint development evaluation; all source videos quality-reviewed; not blind new-user evaluation',
        'independent_live_phone_evaluation_pending':True,'classifier_training_completed':False,
        'feature_names':list(FEATURE_NAMES),'excluded':config['excluded'],'recordings':records,
    }
    write(path,manifest)
    return manifest


def main():
    config=json.loads(CONFIG.read_text())
    audit=ROOT/config['audit_root']
    manifest=freeze(config,audit)
    assert manifest['geometry_implementation_sha256']==digest(ML/'src/repai_press/preparation.py')
    candidates=json.loads((audit/'audit-candidate-summaries.json').read_text())
    by_id={r['id']:r for r in candidates['recordings']}
    protected=[PROJECT/'android/app/src/main/assets'/name for name in
               ('curl_issue_models_v1.json','squat_depth_preview_v1.json','squat_reference_depth_v1.json')]
    before={str(p):digest(p) for p in protected}
    all_rows=[];recording_summaries=[];review=[]
    for record in manifest['recordings']:
        source=Path(manifest['source_root'])/record['relative_path']
        assert digest(source)==record['sha256']
        cache=audit/'poses'/(record['id']+'.json')
        observed=json.loads(cache.read_text())
        assert observed['source_sha256']==record['sha256']
        measurements,cycles=annotate_cycles(observed['frames'],by_id[record['id']]['peaks'],config)
        reps=[]
        for cycle in cycles:
            features=cycle_features(measurements,cycle,config['maximum_reliable_gap_ms'])
            if cycle['start_index'] is not None and cycle['end_index'] is not None:
                rep_frames=[]
                for m in measurements[cycle['start_index']:cycle['end_index']+1]:
                    frame=dict(m)
                    frame['phase']='concentric' if m['time_ms']<cycle['peak_ms'] else 'peak' if m['time_ms']==cycle['peak_ms'] else 'eccentric'
                    rep_frames.append(frame)
            else:rep_frames=[]
            rep={'rep_index':cycle['index'],'annotation':cycle,'features':features,'frames':rep_frames,
                 'label':record['intended_label'],'label_id':record['label_id'],
                 'label_provenance':'source_recording_intended_form_label; no independent trainer re-labelling claimed'}
            reps.append(rep)
            if features['eligible']:
                all_rows.append({'recording_id':record['id'],'source_sha256':record['sha256'],
                    'split':record['split'],'participant_id':record['participant_id'],
                    'rep_index':cycle['index'],'label_id':record['label_id'],
                    'start_ms':cycle['start_ms'],'peak_ms':cycle['peak_ms'],'end_ms':cycle['end_ms'],
                    **features['values']})
            else:review.append({'recording':record['relative_path'],'rep_index':cycle['index'],'reasons':features['reasons']})
        exported={'schema_version':'shoulder-extension-recording-v1','exercise':'shoulder_press',
            'recording':record,'source_pose_cache':str(cache),'source_pose_cache_sha256':digest(cache),
            'pose_model_sha256':observed['pose_model_sha256'],'source_rotation_applied':observed['rotation'],
            'source_frame_count':observed['decoded_frames'],'sampling_target_interval_ms':125,
            'angle_geometry':'image_xy_in_pixels; normalized x/y scaled by image width/height',
            'annotation_method':'visually audited top candidates plus observed lower positions; no fixed eight-rep count',
            'classifier_training_completed':False,'reps':reps}
        write(OUTPUT/'recordings'/(record['id']+'.json'),exported)
        summary={'recording':record['relative_path'],'id':record['id'],'split':record['split'],
                 'label_id':record['label_id'],'cycles':len(cycles),
                 'eligible_cycles':sum(r['features']['eligible'] for r in reps),
                 'expected_owner_reps':8,'count_matches_owner_intention':len(cycles)==8}
        recording_summaries.append(summary)
        print(json.dumps(summary),flush=True)
    write(OUTPUT/'features.json',{'schema_version':'shoulder-feature-table-v1','feature_names':list(FEATURE_NAMES),'rows':all_rows})
    counts={split:{'recordings':sum(r['split']==split for r in recording_summaries),
                   'eligible_repetitions':dict(Counter('correct' if r['label_id']==0 else config['issue'] for r in all_rows if r['split']==split))}
            for split in ('train','validation','test')}
    assert all(digest(Path(p))==h for p,h in before.items())
    receipt={'status':'prepared_pending_boundary_visual_review','recordings':recording_summaries,
             'split_counts':counts,'eligible_repetitions':len(all_rows),'review_required_cycles':review,
             'geometry_implementation_sha256':digest(ML/'src/repai_press/preparation.py'),
             'manifest_sha256':digest(OUTPUT/'manifest.json'),'features_sha256':digest(OUTPUT/'features.json'),
             'protected_app_models_unchanged':True,'classifier_fitted':False,'report_changed':False}
    write(OUTPUT/'preparation-receipt.json',receipt)
    print(json.dumps({'eligible_repetitions':len(all_rows),'split_counts':counts,'review_required':review},indent=2))


if __name__=='__main__':
    main()
