"""One frozen issue-specific experiment on original JSON; development checks only."""
from pathlib import Path
from collections import Counter
import hashlib
import sys
import warnings
import numpy as np
import sklearn
from sklearn.preprocessing import StandardScaler
from sklearn.linear_model import LogisticRegression
from sklearn.exceptions import ConvergenceWarning

ML = Path(__file__).resolve().parents[1]; PROJECT = ML.parent
sys.path.insert(0,str(ML/'src'))
from repai_curl.issue_features import summary_feature, observed_issue_feature
from repai_curl.dataset import build_manifest, write_json
from diagnose_phone_transfer import case_input, read, sha


def binary_score(artifact, feature):
    return (feature-artifact['mean'])/artifact['scale']*artifact['coefficient']+artifact['intercept']


def main():
    config_path = ML/'config/issue_feature_probe_v1.json'; cfg = read(config_path)
    prior_path = ML/'data/development/single-arm-probe-v1/report.json'; prior = read(prior_path)
    diagnosis_path = ML/'data/development/phone-transfer-diagnosis-v1/report.json'
    diagnosis = read(diagnosis_path)
    protected = {**diagnosis['protected_input_hashes'],str(diagnosis_path):sha(diagnosis_path),
                 str(config_path):sha(config_path)}
    assert all(sha(Path(p))==digest for p,digest in protected.items())
    manifest = read(ML/'data/prepared/v1/manifest.json')
    assert build_manifest(ML/'data/raw')==manifest
    refs = [r for r in manifest['reps'] if r['candidate']]
    with np.load(ML/'data/prepared/v1/sequences.npz',allow_pickle=False) as n:
        X = n['X']; assert n['rep_key'].tolist()==[r['rep_key'] for r in refs]
    out = ML/'data/development/issue-feature-probe-v1'; out.mkdir(parents=True,exist_ok=True)
    heads = []
    for issue,definition in cfg['heads'].items():
        feature_rows = []
        for i,ref in enumerate(refs):
            if ref['label'] not in (definition['positive_label'],definition['negative_label']):continue
            columns = (0,1) if issue=='incomplete_extension' else (2,3)
            for side,column in zip(('left','right'),columns):
                feature_rows.append({'rep_key':ref['rep_key'],'session_sha256':ref['session_sha256'],
                    'split':ref['split'],'saved_channel':side,'stored_label':ref['label'],
                    'target':int(ref['label']==definition['positive_label']),
                    'feature':summary_feature(X[i,:,column],issue),'sample_weight':.5})
        training = [r for r in feature_rows if r['split']==cfg['fit_partition'] and r['feature'] is not None]
        evaluation = [r for r in feature_rows if r['split']==cfg['evaluation_partition'] and r['feature'] is not None]
        assert {r['session_sha256'] for r in training}.isdisjoint({r['session_sha256'] for r in evaluation})
        values = np.asarray([[r['feature']] for r in training]); targets = np.array([r['target'] for r in training])
        weights = np.array([r['sample_weight'] for r in training])
        scaler = StandardScaler().fit(values,sample_weight=weights)
        model = LogisticRegression(C=cfg['C'],class_weight=cfg['class_weight'],max_iter=cfg['max_iter'],random_state=cfg['random_state'])
        with warnings.catch_warnings():
            warnings.simplefilter('error',ConvergenceWarning)
            model.fit(scaler.transform(values),targets,sample_weight=weights)
        artifact = {'schema_version':'issue-linear-model-v1','issue':issue,'feature_definition':definition['feature'],
                    'mean':float(scaler.mean_[0]),'scale':float(scaler.scale_[0]),
                    'coefficient':float(model.coef_[0,0]),'intercept':float(model.intercept_[0]),
                    'positive_label':definition['positive_label'],'config_sha256':sha(config_path),
                    'source_fingerprint':manifest['source_fingerprint'],'deployable':False,
                    'meaning':'Uncalibrated model score for a weak intended-label target; not an anatomical limit or accuracy claim.'}
        desired_sign = -1 if definition['expected_coefficient_sign']=='negative' else 1
        sign_ok = artifact['coefficient']*desired_sign > 0
        artifact['expected_direction_check_passes'] = sign_ok
        artifact['zero_logit_feature_value'] = artifact['mean']-artifact['intercept']*artifact['scale']/artifact['coefficient']
        artifact_path=out/f'{issue}.json';write_json(artifact_path,artifact)
        exported=read(artifact_path)
        parity_count=0
        def checked_score(a):
            nonlocal parity_count
            expected=float(model.decision_function(scaler.transform([[a]]))[0])
            actual=binary_score(exported,a)
            assert np.isclose(expected,actual,rtol=1e-12,atol=1e-12)
            assert int(actual>0)==int(model.predict(scaler.transform([[a]]))[0])
            parity_count+=1
            return actual
        for row in training:checked_score(row['feature'])
        for row in evaluation:
            row['logit']=checked_score(row['feature']); row['prediction']=int(row['logit']>0)
        legacy=[]
        for side in ('left','right'):
            subset=[r for r in evaluation if r['saved_channel']==side]
            matrix=[[sum(r['target']==a and r['prediction']==b for r in subset) for b in (0,1)] for a in (0,1)]
            legacy.append({'saved_channel':side,'channel_views':len(subset),'confusion_rows_target_columns_prediction':matrix,
                'not_physical_active_arm_accuracy':True})
        cases=[]
        for case in prior['variants'][0]['development_cases']:
            obs,sequences,rows,side=case_input(case)
            results=[]
            for sequence,row in zip(sequences,rows):
                window={'cycle_id':row['cycle_id'],'status':'RESOLVED','start_ms':row['start_ms'],
                        'end_ms':row['end_ms'],'view_caution':row['recorded_view_caution']}
                result=observed_issue_feature(obs,window,side,issue,cfg['positions'])
                reference=summary_feature(sequence[:,0 if issue=='incomplete_extension' else 1],issue)
                assert result['feature']==reference
                if result['feature'] is not None:
                    result['logit']=checked_score(result['feature']);result['prediction']=int(result['logit']>0)
                else:result['logit']=None;result['prediction']=None
                results.append(result)
            expected = (0 if case['owner_intent']=='normal' else
                1 if (issue=='incomplete_extension' and case['owner_intent']=='incomplete_extension') or
                     (issue=='upper_arm_movement' and case['owner_intent']=='elbow_movement') else None)
            scored=[r for r in results if r['prediction'] is not None]
            screened=[r for r in scored if r['quality_screen_passes']]
            cases.append({'name':case['name'],'owner_intent':case['owner_intent'],'source_type':case['source_type'],
                'expected_from_owner_intent':expected,'resolved_cycles':len(results),'forced_predictions':dict(Counter(str(r['prediction']) for r in scored)),
                'forced_agreements':sum(r['prediction']==expected for r in scored) if expected is not None else None,
                'quality_screened_cycles':len(screened),'quality_screened_agreements':sum(r['prediction']==expected for r in screened) if expected is not None else None,
                'per_rep':results,'excluded_unresolved':case['excluded'],
                'scope':'Previously examined same-person development examples; other-error attempts have no assumed negative ground truth.'})
        write_json(out/f'{issue}_fit_evaluation_manifest.json',feature_rows)
        heads.append({'issue':issue,'fit_unique_reps':len({r['rep_key'] for r in training}),
            'fit_channel_views':len(training),'fit_total_sample_weight':float(weights.sum()),
            'excluded_channel_views_with_no_return':[r for r in feature_rows if r['feature'] is None],
            'artifact':str(artifact_path),'artifact_sha256':sha(artifact_path),'expected_direction_check_passes':sign_ok,
            'numeric_export_parity_predictions':parity_count,'independent_development_feature_extraction_parity':True,
            'legacy_evaluation':legacy,'development_cases':cases})
    assert all(sha(Path(p))==digest for p,digest in protected.items())
    sources = [Path(__file__),ML/'tools/diagnose_phone_transfer.py',ML/'src/repai_curl/issue_features.py',ML/'src/repai_curl/single_arm_probe.py']
    report={'config':cfg,'config_sha256':sha(config_path),'versions':{'numpy':np.__version__,'sklearn':sklearn.__version__},
        'heads':heads,'source_fingerprint':manifest['source_fingerprint'],'protected_input_hashes':protected,
        'source_hashes':{str(p.relative_to(PROJECT)):sha(p) for p in sources},'mobile_deployment_approved':False,'apk_changed':False,
        'limitations':['Old physical active arms and tracking quality remain unresolved; paired views are weak correlated supervision.',
            'Correct targets are collection intent, not reviewed per-rep truth.',
            'No independent accuracy estimate, new participant, phone runtime or Android numeric parity check.',
            'This feature choice follows development-case diagnosis; these same cases cannot become fresh test evidence.',
            'Research confidence/view screens do not replace the app tracking, view, measurement, timing or speech safeguards.']}
    write_json(out/'report.json',report)
    import json
    print(json.dumps({'report':str(out/'report.json'),'heads':[{'issue':h['issue'],'fit_reps':h['fit_unique_reps'],
        'sign_check':h['expected_direction_check_passes'],'legacy':h['legacy_evaluation'],
        'cases':[{k:c[k] for k in ['name','forced_predictions','forced_agreements','quality_screened_cycles','quality_screened_agreements']} for c in h['development_cases']]} for h in heads]},indent=2))


if __name__=='__main__':main()
