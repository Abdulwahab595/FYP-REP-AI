"""Versioned development-only ablation; never tune against v1 final-test clips.

No phone examples participate in fitting/scaling/CV/feature selection. Their
subsequent predictions are explicitly diagnostic with unresolved error labels.
"""
from __future__ import annotations

from collections import Counter
import hashlib
import json
import math
from pathlib import Path
import sys

import numpy as np
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import confusion_matrix, f1_score
from sklearn.model_selection import StratifiedGroupKFold
from sklearn.preprocessing import StandardScaler

PROJECT=Path(__file__).resolve().parents[2]
sys.path.insert(0,str(PROJECT/'ml/src'))
from repai_squat.features import leg_measurement
from repai_squat.training import sample_weights

DATA=PROJECT/'ml/data/squat/v1'
OUTPUT=PROJECT/'ml/data/squat/v2-development'
CONFIG=PROJECT/'ml/config/squat_depth_v2_development.json'


def read(path):return json.loads(path.read_text(encoding='utf-8-sig'))
def digest(path):return hashlib.sha256(path.read_bytes()).hexdigest()
def write(path,value):path.write_text(json.dumps(value,indent=2)+'\n')


def bottom_features(frames,event,side):
    joints=(23,25,27) if side=='left' else (24,26,28)
    values=[]
    for f in frames:
        if not event['start_ms']<=f['time_ms']<=event['end_ms'] or abs(f['time_ms']-event['bottom_ms'])>200:continue
        leg=leg_measurement(f,side)
        if leg['issue'] is not None or leg['confidence']<.8:continue
        p={v[0]:v for v in f['landmarks']};hip,knee=p[joints[0]],p[joints[1]]
        dx=(hip[1]-knee[1])*f['width'];dy=(hip[2]-knee[2])*f['height']
        length=math.hypot(dx,dy)
        if length<=1e-9:continue
        values.append((leg['knee_degrees'],-dy/length))
    if len(values)<3:return None
    return [float(np.median([v[i] for v in values])) for i in (0,1)]


FEATURES={'frozen_knee_p10':['feature'],'bottom_knee_only':['knee_bottom_median'],
          'bottom_thigh_only':['hip_above_knee_bottom_median'],
          'bottom_knee_and_thigh':['knee_bottom_median','hip_above_knee_bottom_median']}


def fit(rows,names,cfg):
    X=np.array([[r[n] for n in names] for r in rows]);y=np.array([r['target'] for r in rows])
    w=sample_weights(rows)
    scaler=StandardScaler().fit(X,sample_weight=w)
    estimator=cfg['estimator']
    classifier=LogisticRegression(C=estimator['C'],class_weight=estimator['class_weight'],
        max_iter=estimator['max_iter'],random_state=cfg['cross_validation']['seed'])
    classifier.fit(scaler.transform(X),y,sample_weight=w)
    p={'features':names,'mean':scaler.mean_.tolist(),'scale':scaler.scale_.tolist(),
       'coefficient':classifier.coef_[0].tolist(),'intercept':float(classifier.intercept_[0]),
       'score_margin':cfg['score_margin']}
    return p


def score(row,p):
    z=sum((row[n]-mean)/scale*coefficient for n,mean,scale,coefficient in zip(p['features'],p['mean'],p['scale'],p['coefficient']))+p['intercept']
    s=1/(1+math.exp(-z)) if z>=0 else math.exp(z)/(1+math.exp(z))
    return {'score':s,'state':'SHALLOW' if s>=p['score_margin'] else 'REFERENCE_DEPTH' if s<=1-p['score_margin'] else 'UNKNOWN'}


def metrics(targets,scores):
    raw=[int(s>=.5) for s in scores]
    assessed=[i for i,s in enumerate(scores) if s>=.8 or s<=.2]
    matrix=confusion_matrix(targets,raw,labels=[0,1])
    return {'n':len(targets),'macro_f1':float(f1_score(targets,raw,average='macro')),
        'confusion_matrix':matrix.tolist(),'order':['reference','shallow'],
        'reference_false_positive_fraction':float(matrix[0,1]/matrix[0].sum()),
        'policy_assessed':len(assessed),'policy_unknown':len(targets)-len(assessed),
        'policy_matrix':confusion_matrix([targets[i] for i in assessed],[raw[i] for i in assessed],labels=[0,1]).tolist()}


def main():
    cfg=read(CONFIG);frozen=read(DATA/'model/frozen-model.json');audit=read(DATA/'features_development.json')
    assert digest(DATA/'model/frozen-model.json')=='60ab40012a9d57e26386e2d9e172807252f16e17a8e5922e22a356cd72bd6d40'
    assert not cfg['final_test_used_for_selection'] and not cfg['phone_labels_used_for_fitting']
    OUTPUT.mkdir(exist_ok=True)
    cache={};rows=[]
    for r in audit['reps']:
        key=r['recording_id']
        if key not in cache:cache[key]=read(DATA/'poses'/f'{key}.json')['frames']
        local=bottom_features(cache[key],r['window'],r['selected_leg']) if r['eligible'] else None
        rows.append(dict(r,knee_bottom_median=local[0] if local else None,
            hip_above_knee_bottom_median=local[1] if local else None))
    fitting=[r for r in rows if r['rep_key'] in frozen['fitting_rep_keys']]
    assert len(fitting)==91 and all(r['split']=='train' and r['hip_above_knee_bottom_median'] is not None for r in fitting)
    y=np.array([r['target'] for r in fitting]);groups=np.array([r['source_sha256'] for r in fitting])
    splits=list(StratifiedGroupKFold(n_splits=3,shuffle=True,random_state=20261206).split(np.zeros(len(y)),y,groups))
    results={};bundles={}
    for name,names in FEATURES.items():
        oof=np.zeros(len(fitting));folds=[]
        for fold,(train,check) in enumerate(splits,1):
            training=[fitting[i] for i in train];checking=[fitting[i] for i in check]
            assert not {r['source_sha256'] for r in training}&{r['source_sha256'] for r in checking}
            p=fit(training,names,cfg)
            scores=[score(r,p)['score'] for r in checking]
            oof[check]=scores
            folds.append({'fold':fold,'train_videos':sorted({r['recording_id'] for r in training}),
                'check_videos':sorted({r['recording_id'] for r in checking}),'metrics':metrics([r['target'] for r in checking],scores)})
        p=fit(fitting,names,cfg);bundles[name]=p
        result={'grouped_oof':metrics(y.tolist(),oof.tolist()),'folds':folds,'parameters':p}
        result['meets_predeclared_development_screen']=(result['grouped_oof']['macro_f1']>=.9 and result['grouped_oof']['reference_false_positive_fraction']<=.1)
        results[name]=result
    # Freeze all development results before viewing any new diagnostic phone scores.
    report={'purpose':'development-only model ablation, no independent accuracy claim','config_sha256':digest(CONFIG),
        'v1_model_sha256':digest(DATA/'model/frozen-model.json'),'fitting_keys':frozen['fitting_rep_keys'],
        'test_videos_used':False,'phone_training_used':False,'results':results,'deployment_approved':False}
    write(OUTPUT/'feature-audit-development.json',{'config_sha256':digest(CONFIG),'rows':rows})
    write(OUTPUT/'development-ablation.json',report)
    write(OUTPUT/'candidate-parameters.json',bundles)
    for name,result in results.items():print(name,json.dumps(result['grouped_oof']),result['parameters'])


if __name__=='__main__':main()
