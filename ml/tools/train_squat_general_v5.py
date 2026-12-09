"""Seal a nested recording-disjoint learned-depth experiment before challenge scoring."""
import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import sys

import numpy as np
import sklearn

ML=Path(__file__).resolve().parents[1]
PROJECT=ML.parent
ROOT=PROJECT.parents[1]
sys.path.insert(0,str(ML/'src'))
from repai_squat.general import bottom_features, margin_state, portable_score
from repai_squat.general_training import fit, metrics, passes, recording_folds, select

DATA=ML/'data/squat/general-v5'
OUT=ML/'models/squat_general/v5'
WORK=ROOT/'work/rep-ai/squat-general-v5'
BATCH=ROOT/'work/rep-ai/squat-intake-2026-12-09'

def read(path):return json.loads(Path(path).read_text(encoding='utf-8-sig'))
def digest(path):return hashlib.sha256(Path(path).read_bytes()).hexdigest()
def write(path,value):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(value,indent=2,allow_nan=False)+'\n',encoding='utf-8')

def fingerprints():
    return {str(p.relative_to(ROOT)):digest(p) for p in [ML/'config/squat_general_v5.json',
        DATA/'development.json',DATA/'preparation-receipt.json',ML/'src/repai_squat/general.py',
        ML/'src/repai_squat/general_training.py',ML/'src/repai_squat/features.py',Path(__file__),
        ML/'tools/prepare_squat_general_v5.py',WORK/'label-review.json',WORK/'EXPERIMENT_PLAN.json',
        BATCH/'participant-split.json']}

def check_protected(data):
    assert all(digest(ROOT/path)==value for path,value in data['protected_original_artifacts'].items())
    for source in data['sources']:
        assert digest(source['pose_source'])==source['pose_sha256']

def compare():
    seal_path=OUT/'selection-seal.json'
    if seal_path.exists():
        seal=read(seal_path);assert seal['input_fingerprints']==fingerprints()
        assert digest(OUT/'candidate-model.json')==seal['model_sha256']
        report=read(OUT/'development-evaluation.json')
        print(json.dumps({k:v for k,v in report.items() if k not in ('folds','predictions','candidate_comparisons')},indent=2));return
    cfg=read(ML/'config/squat_general_v5.json');data=read(DATA/'development.json');rows=data['rows']
    check_protected(data)
    reserved=set(data['reserved_source_hashes'])
    assert not reserved & {r['source_sha256'] for r in rows}
    outer_scores=[None]*len(rows);folds=[]
    for number,(training,held) in enumerate(recording_folds(rows),1):
        chosen,compared=select(training,cfg)
        p=fit(training,chosen['candidate'],cfg)
        for index,row in held:outer_scores[index]=portable_score(row['features'],p)
        folds.append({'fold':number,'held_recording':held[0][1]['recording_id'],
            'training_source_hashes':sorted({r['source_sha256'] for r in training}),
            'held_source_hash':held[0][1]['source_sha256'],'held_examples':len(held),
            'selected_candidate':chosen['candidate'],'inner_passed':chosen['passed'],
            'inner_metrics':chosen['metrics']})
    nested=metrics(rows,outer_scores)
    chosen,compared=select(rows,cfg)
    p=fit(rows,chosen['candidate'],cfg)
    passed=chosen['passed'] and passes(nested,cfg)
    # Frozen numerical export check; these are arithmetic probes, never fitting samples.
    probes=[]
    for thigh in np.linspace(-1,1,401):
        for knee in (30.,90.,150.):
            probes.append({'bottom_thigh_vertical_fraction':float(thigh),'bottom_knee_median_deg':knee})
    logit=np.array([p['intercept']+sum(coef*(row[n]-mean)/scale for n,mean,scale,coef in
        zip(p['feature_names'],p['means'],p['scales'],p['coefficients'])) for row in probes])
    expected=np.where(logit>=0,1/(1+np.exp(-logit)),np.exp(logit)/(1+np.exp(logit)))
    delta=max(abs(portable_score(row,p)-float(value)) for row,value in zip(probes,expected))
    assert delta<1e-12
    model={'schema_version':'squat-general-depth-model-v1','model_id':'squat-general-depth-v5',
        'model_type':'standardized_binary_logistic_regression','feature_version':'observed-bottom-knee-thigh-median-v1',
        **p,'classes':['complete_depth','insufficient_depth'],'positive_class':'insufficient_depth',
        'score_interpretation':'uncalibrated_error_score','view':'fixed_near_side',
        'uncertainty_score_lower':.2,'uncertainty_score_upper':.8,'quality':cfg['quality'],
        'target':cfg['target'],'selected_candidate':chosen['candidate'],'fitting_examples':len(rows),
        'fitting_recordings':sorted({r['recording_id'] for r in rows}),
        'fitting_source_hashes':sorted({r['source_sha256'] for r in rows}),
        'development_screen_passed':passed,'deployed':False,
        'status':'sealed_for_explored_recording_challenge' if passed else 'development_screen_failed_do_not_deploy',
        'scope':'Target-aligned assisted development labels; recording-disjoint nested validation. Participant identity across historical collections is not fully established; no unseen-user accuracy claim.',
        'export_probes':len(probes),'maximum_scalar_score_delta':delta,
        'sklearn_version':sklearn.__version__,'numpy_version':np.__version__}
    report={'status':model['status'],'fitting_examples':len(rows),'fitting_recordings':len(model['fitting_recordings']),
        'class_counts':dict(Counter(r['target'] for r in rows)),
        'selected_candidate':chosen['candidate'],'selected_inner_development':chosen['metrics'],
        'nested_development':nested,'full_selection_passed':chosen['passed'],'nested_screen_passed':passes(nested,cfg),
        'candidate_comparisons':[{k:v for k,v in result.items() if k!='scores'} for result in compared],
        'folds':folds,'predictions':[{'key':r['key'],'source_sha256':r['source_sha256'],'target':r['target'],
            'out_of_fold_score':float(s),'out_of_fold_state':margin_state(float(s))} for r,s in zip(rows,outer_scores)],
        'reserved_challenge_scored':False,'originals_unchanged':True}
    write(OUT/'candidate-model.json',model)
    write(OUT/'development-evaluation.json',report)
    check_protected(data)
    write(seal_path,{'model_sha256':digest(OUT/'candidate-model.json'),
        'development_report_sha256':digest(OUT/'development-evaluation.json'),
        'input_fingerprints':fingerprints(),'challenge_may_be_scored':passed,
        'challenge_scope':cfg['challenge'],'challenge_screen':cfg['challenge_screen']})
    print(json.dumps({k:v for k,v in report.items() if k not in ('folds','predictions','candidate_comparisons')},indent=2))

def challenge():
    seal=read(OUT/'selection-seal.json');assert seal['input_fingerprints']==fingerprints()
    assert seal['model_sha256']==digest(OUT/'candidate-model.json')
    assert seal['development_report_sha256']==digest(OUT/'development-evaluation.json')
    assert seal['challenge_may_be_scored'],'Development screen failed; do not score the challenge or deploy'
    destination=OUT/'recording-challenge.json'
    if destination.exists():print(json.dumps(read(destination),indent=2));return
    cfg=read(ML/'config/squat_general_v5.json');model=read(OUT/'candidate-model.json')
    roles=read(BATCH/'participant-split.json')['records'];rows=[];scores=[];exclusions=[]
    for rec in roles:
        if rec['participant']!='B':continue
        rid=rec['id'];source=read(BATCH/'poses'/f'{rid}.json');signal=read(BATCH/'signals'/f'{rid}.json')
        cycles=read(BATCH/'cycles'/f'{rid}.json')
        assert source['source_sha256']==rec['source_sha256']==signal['source_sha256']
        assert rec['source_sha256'] not in model['fitting_source_hashes']
        events=[e for e in cycles['events'] if e['status']=='COMPLETED']
        for number,event in enumerate(events,1):
            feature=bottom_features(source['frames'],event,signal['selected_leg'],cfg['quality'])
            if not feature['eligible']:
                exclusions.append({'recording':rid,'number':number,'target':rec['intended_label'],'reasons':feature['reasons']});continue
            rows.append({'key':f'{rid}__cycle{number}','recording_id':rid,'source_sha256':rec['source_sha256'],
                'target':rec['intended_label'],'features':feature['features']})
            scores.append(portable_score(feature['features'],model))
    measured=metrics(rows,scores);gate=seal['challenge_screen']
    expected={str(y):sum(r['expected_physical_reps'] for r in roles if r['participant']=='B' and r['intended_label']==y) for y in (0,1)}
    cover={y:measured['per_class'][y]['assessed']/expected[y] for y in expected}
    passed=all(v>=gate['minimum_assessment_coverage_per_class'] for v in cover.values()) and \
        measured['normal_false_corrections']<=gate['maximum_normal_false_corrections'] and \
        measured['assessed_accuracy'] is not None and measured['assessed_accuracy']>=gate['minimum_assessed_accuracy']
    result={'status':'controlled_challenge_passed_phone_pending' if passed else 'challenge_failed_do_not_deploy',
        'model_sha256':seal['model_sha256'],'scope':seal['challenge_scope'],'metrics':measured,
        'coverage_among_intended_cycles':cover,'quality_exclusions':exclusions,'passed':passed,
        'predictions':[{'key':r['key'],'target':r['target'],'score':s,'state':margin_state(s)} for r,s in zip(rows,scores)],
        'model_or_thresholds_retuned':False}
    write(destination,result)
    print(json.dumps({k:v for k,v in result.items() if k!='predictions'},indent=2))

if __name__=='__main__':
    parser=argparse.ArgumentParser();parser.add_argument('stage',choices=('compare','challenge'))
    args=parser.parse_args();compare() if args.stage=='compare' else challenge()
