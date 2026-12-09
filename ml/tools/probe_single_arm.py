"""Fixed offline ablations. First run tools/export_research_returns.ps1."""
from pathlib import Path
from collections import Counter
import sys, json, hashlib, warnings
import numpy as np
import sklearn
from sklearn.preprocessing import StandardScaler
from sklearn.linear_model import LogisticRegression
from sklearn.exceptions import ConvergenceWarning

ROOT=Path(__file__).resolve().parents[1]; PROJECT=ROOT.parent
sys.path.insert(0,str(ROOT/'src'))
from repai_curl.dataset import build_manifest, write_json
from repai_curl.preprocessing import resample_rep
from repai_curl.single_arm_probe import channel_training_views, selected_sequences, phone_case


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def read(path):
    return json.loads(path.read_text(encoding='utf-8-sig'))


def main():
    prepared=ROOT/'data/prepared/v1'; development=ROOT/'data/development'
    out=development/'single-arm-probe-v1'; out.mkdir(parents=True,exist_ok=True)
    config_path=ROOT/'config/single_arm_probe_v1.json'; cfg=read(config_path)
    manifest=read(prepared/'manifest.json')
    if build_manifest(ROOT/'data/raw') != manifest:
        raise ValueError('Original manifest or data changed.')
    frozen={str(p):sha(p) for p in prepared.iterdir() if p.is_file()}
    baseline_files={str(p):sha(p) for p in (development/'legacy-transfer-v1').iterdir() if p.is_file()}
    refs=[r for r in manifest['reps'] if r['candidate']]
    cache={}; sequences=[]
    for row in refs:
        if row['file'] not in cache: cache[row['file']]=read(ROOT/'data/raw'/row['file'])
        rep=next(r for r in cache[row['file']]['reps'] if r['rep_id']==row['rep_id'])
        sequences.append(resample_rep(rep['frames']))
    X=np.stack(sequences); y=np.asarray([r['label'] for r in refs])
    with np.load(prepared/'sequences.npz',allow_pickle=False) as saved:
        assert np.array_equal(X,saved['X'])
        assert [r['rep_key'] for r in refs]==saved['rep_key'].tolist()
    train=np.asarray([r['split']==cfg['fit_partition'] for r in refs])
    evaluation=np.asarray([r['split']==cfg['evaluation_partition'] for r in refs])
    assert np.all(train|evaluation) and not np.any(train&evaluation)
    assert {r['session_sha256'] for r,f in zip(refs,train) if f}.isdisjoint({r['session_sha256'] for r,f in zip(refs,evaluation) if f})
    owner_path=PROJECT/cfg['legacy_range_intent_evidence']; owner=read(owner_path)
    assert owner['intended_condition']=='incomplete_extension' and not owner['raw_labels_and_frozen_manifests_modified']
    owner_video_path=PROJECT/'docs/development_video_owner_confirmation.json'
    owner_video=read(owner_video_path)
    assert all(r['physical_working_arm']=='right' for r in owner_video['applies_to'])
    expected_labels={'normal':'correct','incomplete_extension':'partial_range','elbow_movement':'elbow_moving'}
    cases=[]; input_hashes={str(owner_path):sha(owner_path),str(owner_video_path):sha(owner_video_path)}
    for case in read(ROOT/'config/legacy_transfer_probe_v1.json')['phone_cases']:
        path=development/'phone-coach'/case['file']; record=read(path)
        obs,windows,side=phone_case(record)
        values,rows,excluded=selected_sequences(obs,windows,side,cfg['positions'])
        cases.append({'name':case['file'],'source_type':'phone','owner_intent':case['owner_intent'],
            'legacy_intended_label':expected_labels[case['owner_intent']], 'X':values,'rows':rows,'excluded':excluded})
        input_hashes[str(path)]=sha(path)
    provenance_path=out/'video-windows/export-provenance.json'
    provenance=read(provenance_path); input_hashes[str(provenance_path)]=sha(provenance_path)
    for item in provenance['sources']:
        if sha(Path(item['path'])) != item['sha256']: raise ValueError('Resolver/exporter changed since window export.')
    visual_path=PROJECT/'docs/curl-cycle-visual-review.json'; visual=read(visual_path)
    input_hashes[str(visual_path)]=sha(visual_path)
    for name,intent in [('AbdulCorrectCurl595','normal'),('AbdulIncompleteRangeCurl','incomplete_extension'),('AbdulElbowMovingCurl','elbow_movement')]:
        replay_path=development/'video-replays'/f'{name}.replay.json'
        landmark_path=development/'videos'/f'{name}.landmarks.json'
        window_path=out/'video-windows'/f'{name}.windows.json'
        replay,raw,window_record=read(replay_path),read(landmark_path),read(window_path)
        assert window_record['source_replay']==replay_path.name and window_record['source_replay_sha256']==sha(replay_path)
        assert next(v for v in owner_video['applies_to'] if v['file']==name+'.mp4')['physical_working_arm']=='right'
        assert sha(landmark_path)==replay['input_landmarks_sha256']
        assert replay['source_metadata']['source_sha256']==raw['source_sha256']
        annotations={v['cycle']:v for v in visual['entries'] if v['file']==name+'.mp4'}
        assert len(annotations)==8 and all(v['source_sha256']==raw['source_sha256'] for v in annotations.values())
        raw_by_time={o['timestamp_ms']:o for o in raw['frames']}
        assert len(raw_by_time)==len(raw['frames'])==len(replay['frames'])
        obs=[{**raw_by_time[o['timestamp_ms']], 'normalized_angles':o['normalized_angles']} for o in replay['frames']]
        windows=window_record['windows']
        assert window_record['side']=='right' and len(windows)==8
        for window in windows:
            window['view_caution']=annotations[window['cycle_id']]['body_view_change_caution']
        values,rows,excluded=selected_sequences(obs,windows,'right',cfg['positions'])
        cases.append({'name':name+'.mp4','source_type':'development_video','owner_intent':intent,
            'legacy_intended_label':expected_labels[intent],'X':values,'rows':rows,'excluded':excluded})
        input_hashes.update({str(p):sha(p) for p in [replay_path,landmark_path,window_path]})
    variants=[]
    for variant in cfg['variants']:
        train_values,train_labels,weights=channel_training_views(X[train],y[train],variant)
        flat=train_values.reshape(len(train_values),-1)
        scaler=StandardScaler().fit(flat,sample_weight=weights)
        model=LogisticRegression(C=cfg['C'],class_weight=cfg['class_weight'],max_iter=cfg['max_iter'],random_state=cfg['random_state'])
        with warnings.catch_warnings():
            warnings.simplefilter('error',ConvergenceWarning)
            model.fit(scaler.transform(flat),train_labels,sample_weight=weights)
        artifact=out/f'{variant}.npz'
        np.savez_compressed(artifact,classes=model.classes_,coefficient=model.coef_,intercept=model.intercept_,mean=scaler.mean_,scale=scaler.scale_)
        def predict(values):
            values=values.reshape(len(values),-1)
            prediction=model.predict(scaler.transform(values))
            with np.load(artifact,allow_pickle=False) as export:
                logits=((values-export['mean'])/export['scale'])@export['coefficient'].T+export['intercept']
                assert np.array_equal(prediction,export['classes'][logits.argmax(axis=1)])
            return prediction
        lp=predict(X[evaluation][:,:,[0,2]])
        rp=predict(X[evaluation][:,:,[1,3]])
        legacy={'unique_reps':int(evaluation.sum()),'left_saved_view_label_agreements':int(sum(lp==y[evaluation])),
            'right_saved_view_label_agreements':int(sum(rp==y[evaluation])), 'view_disagreements':int(sum(lp!=rp)),
            'not_physical_active_arm_accuracy':True}
        results=[]
        for case in cases:
            pred=predict(case['X'])
            rows=[{**row,'prediction':str(label),'matches_owner_intended_label':str(label)==case['legacy_intended_label']}
                  for row,label in zip(case['rows'],pred)]
            eligible=[r for r in rows if r['two_angle_quality_screen_passes']]
            results.append({'name':case['name'],'source_type':case['source_type'],'owner_intent':case['owner_intent'],
                'legacy_intended_label':case['legacy_intended_label'], 'cycles':len(rows),'predictions':dict(Counter(pred)),
                'intended_label_agreements':sum(r['matches_owner_intended_label'] for r in rows),
                'quality_screened_cycles':len(eligible),'quality_screened_agreements':sum(r['matches_owner_intended_label'] for r in eligible),
                'per_rep':rows,'excluded':case['excluded'], 'scope':'forced offline predictions; no verified per-rep truth or independent accuracy claim'})
        variants.append({'variant':variant,'fit_unique_reps':int(train.sum()),'fit_channel_views':len(train_values),
            'fit_total_sample_weight':float(weights.sum()), 'artifact':str(artifact),'artifact_sha256':sha(artifact),
            'legacy_evaluation':legacy,'development_cases':results,'numeric_export_parity':True,'deployable':False})
    protected={**frozen,**baseline_files,**input_hashes}
    assert all(sha(Path(path))==digest for path,digest in protected.items())
    assert build_manifest(ROOT/'data/raw')==manifest
    report={'experiment':cfg,'config_sha256':sha(config_path),'source_fingerprint':manifest['source_fingerprint'],
        'versions':{'numpy':np.__version__,'sklearn':sklearn.__version__},'variants':variants,
        'training_rep_keys':[r['rep_key'] for r,f in zip(refs,train) if f],
        'legacy_evaluation_rep_keys':[r['rep_key'] for r,f in zip(refs,evaluation) if f],
        'protected_input_hashes':protected,'source_hashes':{str(p.relative_to(PROJECT)):sha(p) for p in [Path(__file__),ROOT/'src/repai_curl/single_arm_probe.py',ROOT/'src/repai_curl/preprocessing.py']},
        'preserved_originals_frozen_preparation_prior_model_and_inputs':True,'mobile_ready':False,'apk_changed':False,
        'limitations':['Every old training target remains a weak session label, and the physical working arm is unresolved.',
            'Pooled channel views are correlated observations of the same rep, not independent extra training reps.',
            'All six cases are same-person previously examined development examples; no selected winner or independent test.',
            'Quality/view screens preserve uncertainty and include smoothing history; they do not certify correct camera view or form.',
            'Video outputs use the current resolver on existing pose traces; no new inference or phone runtime benchmark.',
            'Normalized-angle, smoothing and segmentation transfer remain approximate. Old acquisition cadence and feature rounding are not replicated exactly.']}
    write_json(out/'report.json',report)
    print(json.dumps({'report':str(out/'report.json'),'variants':[{'name':v['variant'],'legacy':v['legacy_evaluation'],
        'cases':[{'name':c['name'],'predictions':c['predictions'],'intent_agreements':f"{c['intended_label_agreements']}/{c['cycles']}",
                  'screened':f"{c['quality_screened_agreements']}/{c['quality_screened_cycles']}"} for c in v['development_cases']]} for v in variants]},indent=2))


if __name__=='__main__':main()
