"""Development hypothesis: body/camera reference centering of a trained depth head.

Not deployed. Never fit weights or pick thresholds using phone query labels.
The selected phone set is explored diagnostic evidence, not an accuracy test.
"""
import importlib.util
import json
import math
from pathlib import Path

import numpy as np

TOOL=Path(__file__).with_name('explore_squat_depth_v2.py')
SPEC=importlib.util.spec_from_file_location('depth_v2',TOOL)
D=importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(D)


def weighted_median(values,weights):
    ordered=sorted(zip(values,weights))
    half=sum(weights)/2;total=0
    for value,weight in ordered:
        total+=weight
        if total>=half:return float(value)
    raise ValueError('No positive reference weight')


def main():
    cfg=D.read(D.PROJECT/'ml/config/squat_reference_alignment_v1.json')
    artifact=D.read(D.OUTPUT/'candidate-parameters.json')
    head=artifact['bottom_thigh_only']
    frozen=D.read(D.DATA/'model/frozen-model.json')
    audit=D.read(D.OUTPUT/'feature-audit-development.json')
    fitting=[r for r in audit['rows'] if r['rep_key'] in frozen['fitting_rep_keys']]
    assert len(fitting)==91 and all(r['split']=='train' for r in fitting)
    weights=D.sample_weights(fitting)
    refs=[(r,w) for r,w in zip(fitting,weights) if r['target']==0]
    center=weighted_median([r['hip_above_knee_bottom_median'] for r,w in refs],[float(w) for r,w in refs])
    # Mathematically equivalent exported relative-coordinate model.
    relative=dict(head,features=['relative_thigh_difference'],mean=[head['mean'][0]-center])
    assertions=0
    for f in np.linspace(-1,1,41):
        for ref in np.linspace(-1,1,41):
            expected=D.score({'hip_above_knee_bottom_median':float(f-ref+center)},head)
            actual=D.score({'relative_thigh_difference':float(f-ref)},relative)
            assert abs(expected['score']-actual['score'])<1e-12
            assert expected['state']==actual['state']
            assertions+=1
    folder=D.PROJECT.parents[1]/'work/rep-ai/squat-phone-2026-12-06/rep3'
    record=D.read(next(folder.glob('squat_right_1796551706727_*.json')))
    frames=[{'time_ms':f['timestamp_ms'],'width':f['geometry']['processed_width'],
        'height':f['geometry']['processed_height'],
        'landmarks':[[p['index'],p['x'],p['y'],p['z'],p['visibility'],p['presence']] for p in f['landmarks']]} for f in record['frames']]
    rows=[]
    for rep in record['reps']:
        m=rep['motion'];event={'start_ms':m['start_ms'],'end_ms':m['end_ms'],'bottom_ms':m['flexion_peak_ms']}
        local=D.bottom_features(frames,event,record['side']) if rep['input']['eligible'] else None
        r={'rep':rep['number'],'original':rep['result'],'quality_eligible':rep['input']['eligible'],
           'bottom_knee_median':local[0] if local else None,
           'hip_above_knee_bottom_median':local[1] if local else None}
        if local:r['uncentered_thigh_result']=D.score({'hip_above_knee_bottom_median':local[1]},head)
        rows.append(r)
    support=rows[:cfg['reference_support_reps']]
    assert len(support)==2 and all(r['quality_eligible'] and r['original']['state']=='REFERENCE_DEPTH' and
        r['uncentered_thigh_result']['state']=='REFERENCE_DEPTH' for r in support)
    live_reference=float(np.median([r['hip_above_knee_bottom_median'] for r in support]))
    for r in rows:
        r['role']='reference_support_not_independent_validation' if r['rep']<=2 else 'unvalidated_development_query'
        if r['quality_eligible']:
            delta=r['hip_above_knee_bottom_median']-live_reference
            r['relative_difference']=delta;r['aligned_result']=D.score({'relative_thigh_difference':delta},relative)
    result={'status':'hypothesis only, not integrated or accepted as improved phone accuracy',
        'weights_trained_on_phone_data':False,'v1_model_unchanged':True,
        'training_reference_center':center,'live_reference_from_two_support_reps':live_reference,
        'reference_support_spread':abs(support[0]['hip_above_knee_bottom_median']-support[1]['hip_above_knee_bottom_median']),
        'same_recording_queries_are_independent_evaluation':False,'numeric_equivalence_cases':assertions,
        'relative_head':relative,'phone_session':record['session_id'],'rows':rows,'limitations':cfg['limitations']}
    D.write(D.OUTPUT/'reference-alignment-investigation.json',result)
    print(json.dumps(result,indent=2))


if __name__=='__main__':main()
