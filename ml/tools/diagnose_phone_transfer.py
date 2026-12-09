"""Explain saved-model failures without fitting, selecting or changing any model."""
from pathlib import Path
import hashlib
import json
import sys
import numpy as np

ML = Path(__file__).resolve().parents[1]
PROJECT = ML.parent
sys.path.insert(0, str(ML/'src'))
from repai_curl.single_arm_probe import selected_sequences, phone_case
from repai_curl.preprocessing import resample_rep
from repai_curl.dataset import write_json


def read(path):
    return json.loads(path.read_text(encoding='utf-8-sig'))


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def case_input(case):
    """Reuse frozen development identities, exclusions and quality cautions."""
    development = ML/'data/development'
    if case['source_type'] == 'phone':
        record = read(development/'phone-coach'/case['name'])
        observations, windows, side = phone_case(record)
    else:
        name = Path(case['name']).stem
        raw = read(development/'videos'/f'{name}.landmarks.json')
        replay = read(development/'video-replays'/f'{name}.replay.json')
        by_time = {r['timestamp_ms']:r for r in raw['frames']}
        observations = [{**by_time[r['timestamp_ms']], 'normalized_angles':r['normalized_angles'],
                         'pixel_scaled_angles':r['pixel_scaled_angles']} for r in replay['frames']]
        windows = read(development/'single-arm-probe-v1/video-windows'/f'{name}.windows.json')['windows']
        cautions = {r['cycle']:r['body_view_change_caution'] for r in read(PROJECT/'docs/curl-cycle-visual-review.json')['entries'] if r['file']==case['name']}
        for w in windows: w['view_caution'] = cautions[w['cycle_id']]
        side = 'right'
    X, rows, excluded = selected_sequences(observations, windows, side)
    assert [r['cycle_id'] for r in rows] == [r['cycle_id'] for r in case['per_rep']]
    assert excluded == case['excluded']
    for actual, saved in zip(rows, case['per_rep']):
        assert all(saved[k] == v for k,v in actual.items())
    return observations, X, rows, side


def sequence_description(a):
    elbow, shoulder = a[:,0], a[:,1]
    return {'start_elbow':float(elbow[0]),'end_elbow':float(elbow[-1]),
            'minimum_elbow':float(elbow.min()),'maximum_elbow':float(elbow.max()),
            'trough_fraction':float(elbow.argmin()/(len(a)-1)),
            'shoulder_median':float(np.median(shoulder)),
            'shoulder_p90_p10_span':float(np.percentile(shoulder,90)-np.percentile(shoulder,10))}


def aggregate(rows):
    return {key:dict(zip(['p10','median','p90'],np.percentile([r[key] for r in rows],[10,50,90]).tolist())) for key in rows[0]}


def main():
    out = ML/'data/development/phone-transfer-diagnosis-v1'
    out.mkdir(parents=True, exist_ok=True)
    previous_path = ML/'data/development/single-arm-probe-v1/report.json'
    previous = read(previous_path)
    protected = {**previous['protected_input_hashes'], str(previous_path):sha(previous_path)}
    for v in previous['variants']: protected[v['artifact']] = v['artifact_sha256']
    assert all(sha(Path(path))==digest for path,digest in protected.items())
    manifest = read(ML/'data/prepared/v1/manifest.json')
    refs = [r for r in manifest['reps'] if r['candidate']]
    cache, legacy_rows = {}, []
    for ref in refs:
        if ref['split'] != 'development': continue
        if ref['file'] not in cache: cache[ref['file']] = read(ML/'data/raw'/ref['file'])
        rep = next(r for r in cache[ref['file']]['reps'] if r['rep_id']==ref['rep_id'])
        a = resample_rep(rep['frames'])
        t = np.array([f['timestamp'] for f in rep['frames']])
        for side, columns in [('left',[0,2]),('right',[1,3])]:
            legacy_rows.append({'rep_key':ref['rep_key'],'label':ref['label'],'saved_channel':side,
                'measurements':{**sequence_description(a[:,columns]),'duration_ms':float(t[-1]-t[0]),
                    'median_sample_gap_ms':float(np.median(np.diff(t))), 'maximum_sample_gap_ms':float(np.diff(t).max())}})
    legacy_summary = {f'{label}/{side}':aggregate([r['measurements'] for r in legacy_rows if r['label']==label and r['saved_channel']==side])
        for label in ['correct','partial_range','elbow_moving'] for side in ['left','right']}
    cases, decomposition = [], []
    for case in previous['variants'][0]['development_cases']:
        obs,X,rows,side = case_input(case)
        t = np.array([r['timestamp_ms'] for r in obs])
        fields = [side+'_elbow',side+'_shoulder']
        normalized = np.array([[r['normalized_angles'][k] for k in fields] for r in obs])
        pixels = np.array([[r['pixel_scaled_angles'][k] for k in fields] for r in obs])
        smooth = lambda a:np.stack([a[max(0,i-4):i+1].mean(0) for i in range(len(a))])
        difference = np.abs(smooth(normalized)-smooth(pixels))
        per_rep = []
        for a,row in zip(X,rows):
            ix = np.flatnonzero((t>=row['start_ms']) & (t<=row['end_ms']))
            per_rep.append({'cycle_id':row['cycle_id'],**sequence_description(a),
                'duration_ms':row['end_ms']-row['start_ms'],'median_sample_gap_ms':float(np.median(np.diff(t[ix]))),
                'normalized_vs_pixel_mean_absolute_difference':dict(zip(['elbow','shoulder'],difference[ix].mean(0).tolist())),
                'quality_screen_passes':row['two_angle_quality_screen_passes']})
        cases.append({'name':case['name'],'owner_intent':case['owner_intent'],'per_rep':per_rep,'excluded':case['excluded']})
        for variant in previous['variants']:
            with np.load(variant['artifact'],allow_pickle=False) as model:
                z=(X.reshape(len(X),-1)-model['mean'])/model['scale']
                scores=z@model['coefficient'].T+model['intercept']
                labels=model['classes'][scores.argmax(1)]
                expected_case=next(c for c in variant['development_cases'] if c['name']==case['name'])
                assert labels.tolist()==[r['prediction'] for r in expected_case['per_rep']]
                if case['owner_intent']!='incomplete_extension' or case['source_type']!='phone': continue
                intended=int(np.flatnonzero(model['classes']=='partial_range')[0])
                for i,row in enumerate(rows):
                    competitor=max([j for j in range(3) if j!=intended],key=lambda j:scores[i,j])
                    contributions=(z[i]*(model['coefficient'][intended]-model['coefficient'][competitor])).reshape(32,2)
                    intercept=float(model['intercept'][intended]-model['intercept'][competitor])
                    margin=float(scores[i,intended]-scores[i,competitor])
                    assert np.isclose(contributions.sum()+intercept,margin,rtol=1e-10,atol=1e-10)
                    decomposition.append({'variant':variant['variant'],'cycle_id':row['cycle_id'],'prediction':str(labels[i]),
                        'strongest_other_label':str(model['classes'][competitor]),'partial_range_minus_other_logit':margin,
                        'intercept_contribution':intercept,'elbow_contribution':float(contributions[:,0].sum()),
                        'shoulder_contribution':float(contributions[:,1].sum()),
                        'quarter_contributions':[float(part.sum()) for part in np.split(contributions,4)],
                        'interpretation':'Exact model arithmetic; channel contributions depend on the training-mean reference and are not a causal explanation of human form.'})
    assert all(sha(Path(path))==digest for path,digest in protected.items())
    result={'date':'2026-10-06','role':'offline diagnosis; no refit, relabeling, model selection or app change',
        'protected_input_hashes':protected,'script_sha256':sha(Path(__file__)),
        'unique_development_training_reps':400,'correlated_saved_views':len(legacy_rows),
        'legacy_training_summary':legacy_summary,'development_cases':cases,
        'incomplete_phone_exact_logit_decomposition':decomposition,
        'all_previous_development_predictions_reproduced':True,
        'causal_root_cause_proven':False,'mobile_deployment_approved':False}
    write_json(out/'report.json',result)
    print(json.dumps({'report':str(out/'report.json'),'incomplete_phone_logit_decomposition':[
        {k:r[k] for k in ['variant','cycle_id','prediction','partial_range_minus_other_logit','elbow_contribution','shoulder_contribution','quarter_contributions']} for r in decomposition]},indent=2))


if __name__=='__main__':main()
