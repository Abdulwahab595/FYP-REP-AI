"""Versioned reference-free candidate. Needs fresh labelled recordings before deployment.

Original fitting membership and model files remain frozen. One visually reviewed
phone session is explicitly promoted to development/fitting data in this NEW
experiment, so it must never be called independent validation for this candidate.
"""
from pathlib import Path
from collections import Counter
import hashlib,json,math,sys
import numpy as np
from sklearn.linear_model import LogisticRegression
from sklearn.preprocessing import StandardScaler
from sklearn.model_selection import StratifiedGroupKFold
from sklearn.metrics import confusion_matrix,f1_score

P=Path(__file__).resolve().parents[2]
ROOT=P.parents[1]
sys.path.insert(0,str(P/'ml/src'))
from repai_squat.features import leg_measurement
DATA=P/'ml/data/squat/v1'
OUT=P/'ml/data/squat/general-v3-candidate'
PHONE=ROOT/'work/rep-ai/squat-v18/latest-phone-audit/squat_right_1796724174695_d26f76bc-9c4f-48a7-8ef3-fd826dd0e8cf.json'

def read(p):return json.loads(p.read_text(encoding='utf-8-sig'))
def digest(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def write(p,r):p.write_text(json.dumps(r,indent=2,allow_nan=False)+'\n')

def features(frames,event,side):
    ids=(23,25,27) if side=='left' else (24,26,28)
    rows=[];times=[]
    for f in frames:
        if not event['start_ms']<=f['time_ms']<=event['end_ms'] or abs(f['time_ms']-event['bottom_ms'])>200:continue
        leg=leg_measurement(f,side)
        if leg['issue'] is not None or leg['confidence']<.8:continue
        by={p[0]:p for p in f['landmarks']};hip,knee=by[ids[0]],by[ids[1]]
        dx=(knee[1]-hip[1])*f['width'];dy=(knee[2]-hip[2])*f['height'];length=math.hypot(dx,dy)
        if length<=1e-9:continue
        rows.append([leg['knee_degrees'],dy/length]);times.append(f['time_ms'])
    if len(rows)<3:return None
    if max(np.diff(times),default=0)>200:return None
    return [float(np.median([r[i] for r in rows])) for i in (0,1)]

def weights(rows):
    """Equal class totals; equal source-domain totals within class; then recording."""
    domains={y:{r['domain'] for r in rows if r['target']==y} for y in (0,1)}
    counts=Counter((r['target'],r['domain'],r['source_sha256']) for r in rows)
    records={(y,d):{r['source_sha256'] for r in rows if r['target']==y and r['domain']==d}
             for y in (0,1) for d in domains[y]}
    w=np.array([len(rows)/(2*len(domains[r['target']])*len(records[r['target'],r['domain']])*
        counts[r['target'],r['domain'],r['source_sha256']]) for r in rows])
    for y in (0,1):
        assert abs(sum(x for x,r in zip(w,rows) if r['target']==y)-len(rows)/2)<1e-9
    return w

def fit(rows):
    X=np.array([r['features'] for r in rows]);y=np.array([r['target'] for r in rows]);w=weights(rows)
    s=StandardScaler().fit(X,sample_weight=w)
    m=LogisticRegression(C=1,class_weight=None,max_iter=2000,random_state=20261208)
    m.fit(s.transform(X),y,sample_weight=w)
    return s,m

def metrics(y,scores):
    predicted=np.array(scores)>=.5;matrix=confusion_matrix(y,predicted,labels=[0,1])
    assessed=np.array([(s<=.2 or s>=.8) for s in scores])
    return {'n':len(y),'matrix':matrix.tolist(),'matrix_order':['complete_depth','insufficient_depth'],
        'macro_f1':float(f1_score(y,predicted,average='macro')),
        'normal_false_positive_fraction':float(matrix[0,1]/sum(matrix[0])),
        'policy_assessed':int(sum(assessed)),'policy_unknown':int(sum(~assessed)),
        'policy_coverage':float(np.mean(assessed)),
        'policy_assessed_matrix':confusion_matrix(np.array(y)[assessed],predicted[assessed],labels=[0,1]).tolist()}

def main():
    OUT.mkdir(parents=True,exist_ok=True)
    seal={'original_model_sha256':digest(DATA/'model/frozen-model.json'),
          'original_feature_table_sha256':digest(DATA/'features_development.json'),
          'phone_record_sha256':digest(PHONE),'script_sha256':digest(Path(__file__))}
    if (OUT/'candidate-seal.json').exists():
        assert read(OUT/'candidate-seal.json')==seal,'Inputs changed: use a new candidate version'
        print(json.dumps(read(OUT/'candidate-evaluation.json'),indent=2));return
    frozen=read(DATA/'model/frozen-model.json');audit=read(DATA/'features_development.json');cache={};rows=[]
    for r in audit['reps']:
        if r['rep_key'] not in frozen['fitting_rep_keys']:continue
        rid=r['recording_id']
        if rid not in cache:cache[rid]=read(DATA/'poses'/f'{rid}.json')['frames']
        f=features(cache[rid],r['window'],r['selected_leg'])
        assert f is not None,r['rep_key']
        rows.append({'key':r['rep_key'],'source_sha256':r['source_sha256'],'recording_id':rid,
            'target':r['target'],'domain':'original_trainer','features':f,'label_provenance':r['label_provenance']})
    assert len(rows)==91
    phone=read(PHONE)
    frames=[{'time_ms':f['timestamp_ms'],'width':f['geometry']['processed_width'],'height':f['geometry']['processed_height'],
        'landmarks':[[p[k] for k in ('index','x','y','z','visibility','presence')] for p in f['landmarks']]} for f in phone['frames']]
    # Explicit visual labels, independent of the app's previous decisions.
    # Setup3 is a stepping movement and is not a squat-training example.
    labels={('setup',1):0,('setup',2):1,('setup',4):0,('setup',5):0,
            ('working',1):1,('working',2):0,('working',3):1,('working',4):0,
            ('working',5):1,('working',6):0,('working',7):1,('working',8):0}
    exclusions=[]
    for kind,reps in [('setup',phone['reference_attempts']),('working',phone['reps'])]:
        for r in reps:
            key=(kind,r['number'])
            if key not in labels:exclusions.append({'key':list(key),'reason':'visible_step_not_squat'});continue
            e={**r['motion'],'bottom_ms':r['motion']['flexion_peak_ms']};f=features(frames,e,phone['side'])
            if f is None:exclusions.append({'key':list(key),'reason':'insufficient_reliable_bottom_measurements'});continue
            rows.append({'key':phone['session_id']+f'__{kind}{r["number"]}','recording_id':phone['session_id'],
                'source_sha256':digest(PHONE),'target':labels[key],'domain':'phone_development','features':f,
                'label_provenance':'assistant_visual_review_of_real_video; depth_only; not independent trainer certification'})
    assert len(rows)==100 and Counter(r['domain'] for r in rows)=={'original_trainer':91,'phone_development':9}
    assert len({r['key'] for r in rows})==len(rows)
    y=np.array([r['target'] for r in rows]);groups=np.array([r['source_sha256'] for r in rows]);oof=np.zeros(len(rows));folds=[]
    for index,(a,b) in enumerate(StratifiedGroupKFold(n_splits=3,shuffle=True,random_state=20261208).split(np.zeros(len(rows)),y,groups),1):
        train=[rows[i] for i in a];val=[rows[i] for i in b]
        assert not {r['source_sha256'] for r in train}&{r['source_sha256'] for r in val}
        s,m=fit(train);oof[b]=m.predict_proba(s.transform([r['features'] for r in val]))[:,1]
        folds.append({'fold':index,'fit_recordings':sorted({r['recording_id'] for r in train}),
            'check_recordings':sorted({r['recording_id'] for r in val}),'metrics':metrics(y[b],oof[b])})
    s,m=fit(rows)
    parameters={'means':s.mean_.tolist(),'scales':s.scale_.tolist(),'coefficients':m.coef_[0].tolist(),'intercept':float(m.intercept_[0])}
    probe=np.array([[k,t] for k in np.linspace(0,180,37) for t in np.linspace(-1,1,41)])
    actual=parameters['intercept']+np.sum((probe-s.mean_)/s.scale_*m.coef_[0],axis=1)
    delta=float(np.max(np.abs(actual-m.decision_function(s.transform(probe)))))
    assert delta<1e-10 and np.isfinite(actual).all()
    measured=metrics(y,oof)
    status='candidate_requires_fresh_validation'
    if measured['macro_f1']<.9 or measured['normal_false_positive_fraction']>.1 or measured['policy_coverage']<.75:
        status='candidate_fails_development_screen_do_not_deploy'
    report={'status':status,'fitting_examples':len(rows),'class_support':dict(Counter(int(r['target']) for r in rows)),
        'source_domain_support':dict(Counter(r['domain'] for r in rows)),
        'grouped_oof':measured,'folds':folds,'export_probe_cases':len(probe),'export_maximum_logit_delta':delta,
        'phone_session_is_now_fitting_data':True,'fresh_validation_completed':False,
        'original_model_and_results_unchanged':True,'excluded_phone_movements':exclusions,
        'scope':'One trainer source plus one already explored phone session; participant independence unverified. CV is development evidence. Fresh labelled videos required; no deployment or broad accuracy claim.'}
    model={'schema':'squat-general-candidate-v3','id':'squat-knee-thigh-domain-balanced-v3',
        'features':['bottom_knee_median_deg','bottom_thigh_vertical_fraction'],**parameters,
        'uncertainty_band':{'lower':.2,'upper':.8},'score_meaning':'uncalibrated_error_score',
        'runtime_reference_reps_required':False,'deployed':False,'status':status,
        'target':'approximately thigh-parallel or lower; not extreme maximum depth',
        'quality':{'minimum_joint_confidence':.8,'bottom_window_ms':200,'minimum_bottom_samples':3,'maximum_support_gap_ms':200},
        'fit_weighting':'equal classes; equal original-trainer/phone domains within class; equal recording contribution within domain/class',
        'fitting_examples':len(rows),'fitting_source_sha256':sorted(set(groups)),
        'fresh_evaluation_required':True,'participant_generalization_established':False}
    write(OUT/'fitting-examples.json',{'rows':rows,'exclusions':exclusions})
    write(OUT/'candidate-model.json',model);write(OUT/'candidate-evaluation.json',report);write(OUT/'candidate-seal.json',seal)
    print(json.dumps({k:report[k] for k in ['status','fitting_examples','class_support','source_domain_support','grouped_oof','export_probe_cases','export_maximum_logit_delta','excluded_phone_movements']},indent=2))

if __name__=='__main__':main()
