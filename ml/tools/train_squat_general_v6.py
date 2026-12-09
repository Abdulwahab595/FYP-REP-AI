"""Freeze domain-aware nested development selection before any fresh phone scoring."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import sys

import numpy as np
import sklearn
from sklearn.linear_model import LogisticRegression
from sklearn.preprocessing import StandardScaler

ML=Path(__file__).resolve().parents[1]
PROJECT=ML.parent
ROOT=PROJECT.parents[1]
sys.path.insert(0,str(ML/'src'))
from repai_squat.general import margin_state, portable_score
from repai_squat.general_training import fit, metrics, passes, recording_folds, sample_weights
from repai_squat.general_selection import domain_metrics, domain_passes, select

DATA=ML/'data/squat/general-v6'
OUT=ML/'models/squat_general/v6'
WORK=ROOT/'work/rep-ai/squat-general-v6'

def read(path):return json.loads(Path(path).read_text(encoding='utf-8-sig'))
def digest(path):return hashlib.sha256(Path(path).read_bytes()).hexdigest()
def write(path,value):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(value,indent=2,allow_nan=False)+'\n',encoding='utf-8')

def fingerprints():
    paths=[ML/'config/squat_general_v6.json',DATA/'development.json',DATA/'preparation-receipt.json',
        ML/'src/repai_squat/general.py',ML/'src/repai_squat/general_training.py',
        ML/'src/repai_squat/general_selection.py',ML/'src/repai_squat/features.py',Path(__file__),
        ML/'tools/prepare_squat_general_v6.py',WORK/'EXPERIMENT_PLAN.json',
        ROOT/'work/rep-ai/squat-general-v5/label-review.json']
    return {str(path.relative_to(ROOT)):digest(path) for path in paths}

def check_originals(data):
    assert all(digest(ROOT/path)==expected for path,expected in data['protected_original_artifacts'].items())
    assert all(digest(source['pose_source'])==source['pose_sha256'] for source in data['sources'])

def main():
    seal_path=OUT/'selection-seal.json'
    if seal_path.exists():
        seal=read(seal_path)
        assert seal['input_fingerprints']==fingerprints()
        assert digest(OUT/'candidate-model.json')==seal['model_sha256']
        assert digest(OUT/'development-evaluation.json')==seal['evaluation_sha256']
        report=read(OUT/'development-evaluation.json')
        print(json.dumps({k:v for k,v in report.items() if k not in ('folds','predictions','comparisons')},indent=2));return
    data=read(DATA/'development.json');cfg=read(ML/'config/squat_general_v6.json');rows=data['rows']
    before=fingerprints();check_originals(data)
    scores=[None]*len(rows);folds=[]
    total=len({r['source_sha256'] for r in rows})
    for number,(train,held) in enumerate(recording_folds(rows),1):
        chosen,compared=select(train,cfg)
        p=fit(train,chosen['candidate'],cfg)
        for index,row in held:scores[index]=portable_score(row['features'],p)
        folds.append({'fold':number,'held_recording':held[0][1]['recording_id'],
            'training_source_hashes':sorted({r['source_sha256'] for r in train}),
            'held_source_hash':held[0][1]['source_sha256'],'held_examples':len(held),
            'selected_candidate':chosen['candidate'],'inner_passed':chosen['passed']})
        print(f"Nested development fold {number}/{total} complete; held source={held[0][1]['recording_id']}",flush=True)
    nested=metrics(rows,scores);nested_domains=domain_metrics(rows,scores)
    chosen,compared=select(rows,cfg)
    p=fit(rows,chosen['candidate'],cfg)
    passed=chosen['passed'] and passes(nested,cfg) and domain_passes(nested_domains,cfg)
    probes=[{'bottom_thigh_vertical_fraction':float(thigh),'bottom_knee_median_deg':knee}
        for thigh in np.linspace(-1,1,401) for knee in (30.,90.,150.)]
    # Reproduce the final estimator independently and compare its actual predictions
    # with portable arithmetic. Probe grids never enter fitting.
    names=p['feature_names'];weights=sample_weights(rows)
    x=np.array([[r['features'][name] for name in names] for r in rows]);y=[r['target'] for r in rows]
    scaler=StandardScaler().fit(x,sample_weight=weights)
    estimator=LogisticRegression(C=chosen['candidate']['C'],max_iter=cfg['maximum_iterations'],random_state=cfg['seed'])
    estimator.fit(scaler.transform(x),y,sample_weight=weights)
    assert np.max(np.abs(scaler.mean_-p['means']))<1e-12
    assert np.max(np.abs(estimator.coef_[0]-p['coefficients']))<1e-12
    expected=estimator.predict_proba(scaler.transform([[r[name] for name in names] for r in probes]))[:,1]
    delta=max(abs(portable_score(r,p)-float(value)) for r,value in zip(probes,expected))
    assert delta<1e-12
    status='development_passed_fresh_phone_challenge_pending' if passed else 'development_failed_do_not_deploy'
    model={'schema_version':'squat-general-depth-model-v1','model_id':'squat-general-depth-v6',
        'model_type':'standardized_binary_logistic_regression','feature_version':'observed-bottom-knee-thigh-median-v1',
        **p,'classes':['complete_depth','insufficient_depth'],'positive_class':'insufficient_depth',
        'score_interpretation':'uncalibrated_error_score','view':'fixed_near_side',
        'uncertainty_score_lower':.2,'uncertainty_score_upper':.8,'quality':cfg['quality'],'target':cfg['target'],
        'selected_candidate':chosen['candidate'],'fitting_examples':len(rows),
        'fitting_recordings':sorted({r['recording_id'] for r in rows}),
        'fitting_source_hashes':sorted({r['source_sha256'] for r in rows}),
        'all_four_pilot_clips_are_development':True,'runtime_reference_reps_required':False,
        'development_screen_passed':passed,'fresh_phone_challenge_pending':True,'deployed':False,'status':status,
        'scope':'Target-aligned assisted visual labels, nested whole-recording development validation. Former B pilot clips are now development. Earlier participant overlap is unresolved; no unseen-user accuracy claim.',
        'export_probes':len(probes),'maximum_estimator_portable_score_delta':delta,
        'sklearn_version':sklearn.__version__,'numpy_version':np.__version__}
    report={'status':status,'examples':len(rows),'recordings':total,
        'class_counts':dict(Counter(r['target'] for r in rows)),'selected_candidate':chosen['candidate'],
        'selected_grouped_development':chosen['metrics'],'selected_domain_results':chosen['domain_metrics'],
        'nested_development':nested,'nested_domain_results':nested_domains,
        'aggregate_nested_passed':passes(nested,cfg),'domain_nested_passed':domain_passes(nested_domains,cfg),
        'full_selection_passed':chosen['passed'],'development_passed':passed,
        'comparisons':[{k:v for k,v in r.items() if k!='scores'} for r in compared],
        'folds':folds,'predictions':[{'key':row['key'],'domain':row['domain'],'source_sha256':row['source_sha256'],
            'target':row['target'],'out_of_fold_score':float(score),'out_of_fold_state':margin_state(float(score))}
            for row,score in zip(rows,scores)],
        'fresh_phone_scored':False,'prior_model_and_report_files_changed':False}
    assert fingerprints()==before,'Inputs changed during comparison'
    check_originals(data)
    write(OUT/'candidate-model.json',model)
    write(OUT/'development-evaluation.json',report)
    write(seal_path,{'model_sha256':digest(OUT/'candidate-model.json'),
        'evaluation_sha256':digest(OUT/'development-evaluation.json'),'input_fingerprints':before,
        'development_passed':passed,'independent_phone_validation_pending':True,
        'phone_challenge_protocol':{'planned_normal_reps':[1,2,3,7,8],'planned_shallow_reps':[4,5,6],
            'use_actual_owner_rep_labels_if_protocol_differed':True,'whole_record_out_of_fitting':True,
            'do_not_retune_on_challenge':True},'challenge_screen':cfg['challenge_screen']})
    print(json.dumps({k:v for k,v in report.items() if k not in ('folds','predictions','comparisons')},indent=2),flush=True)

if __name__=='__main__':main()
