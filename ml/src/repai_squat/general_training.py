"""Recording-disjoint selection for the separately versioned absolute-depth experiment."""
from collections import Counter
import warnings

import numpy as np
from sklearn.exceptions import ConvergenceWarning
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, confusion_matrix, f1_score
from sklearn.preprocessing import StandardScaler

from .general import margin_state, portable_score


def validate_rows(rows):
    if not rows or {r['target'] for r in rows}!={0,1}:
        raise ValueError('Both classes are required')
    if len({r['key'] for r in rows})!=len(rows):
        raise ValueError('Duplicate cycle keys')
    sources={};names={}
    for row in rows:
        if row.get('role')!='development':raise ValueError('Only development rows may fit/select')
        rid=row['recording_id'];sha=row['source_sha256']
        if rid in sources and sources[rid]!=sha:raise ValueError('Recording hash changed')
        if sha in names and names[sha]!=rid:raise ValueError('Repeated source under a second identity')
        sources[rid]=sha;names[sha]=rid


def sample_weights(rows):
    domains={target:{r['domain'] for r in rows if r['target']==target} for target in (0,1)}
    count=Counter((r['target'],r['domain'],r['source_sha256']) for r in rows)
    records={(y,d):{r['source_sha256'] for r in rows if r['target']==y and r['domain']==d}
        for y in (0,1) for d in domains[y]}
    return np.array([len(rows)/(2*len(domains[r['target']])*len(records[r['target'],r['domain']])*
        count[r['target'],r['domain'],r['source_sha256']]) for r in rows])


def fit(rows,candidate,cfg):
    validate_rows(rows)
    names=candidate['features'];x=np.array([[r['features'][n] for n in names] for r in rows])
    if not np.isfinite(x).all():raise ValueError('Non-finite features')
    y=np.array([r['target'] for r in rows]);weights=sample_weights(rows)
    scaler=StandardScaler().fit(x,sample_weight=weights)
    classifier=LogisticRegression(C=candidate['C'],max_iter=cfg['maximum_iterations'],random_state=cfg['seed'])
    with warnings.catch_warnings():
        warnings.simplefilter('error',ConvergenceWarning)
        classifier.fit(scaler.transform(x),y,sample_weight=weights)
    parameters={'feature_names':names,'means':scaler.mean_.tolist(),'scales':scaler.scale_.tolist(),
        'coefficients':classifier.coef_[0].tolist(),'intercept':float(classifier.intercept_[0])}
    coefficients=dict(zip(names,parameters['coefficients']))
    if coefficients['bottom_thigh_vertical_fraction']<=0 or coefficients.get('bottom_knee_median_deg',0)<0:
        raise ValueError('Fitted direction contradicts the feature definition')
    return parameters


def metrics(rows,scores):
    if len(rows)!=len(scores) or not rows:raise ValueError('Aligned nonempty predictions required')
    targets=np.array([r['target'] for r in rows]);scores=np.array(scores,dtype=float)
    states=[margin_state(float(score)) for score in scores]
    raw=scores>=.5;assessed=np.array([state!='UNKNOWN' for state in states])
    matrix=confusion_matrix(targets,raw,labels=[0,1])
    per_class={str(y):{'total':int(sum(targets==y)),'assessed':int(sum(assessed & (targets==y))),
        'coverage':float(np.mean(assessed[targets==y]))} for y in (0,1)}
    return {'examples':len(rows),'recordings':len({r['source_sha256'] for r in rows}),
        'matrix_order':['complete_depth','insufficient_depth'],'raw_confusion_matrix':matrix.tolist(),
        'raw_accuracy':float(accuracy_score(targets,raw)),
        'raw_macro_f1':float(f1_score(targets,raw,labels=[0,1],average='macro',zero_division=0)),
        'raw_normal_false_prediction_fraction':float(matrix[0,1]/sum(targets==0)),
        'assessed':int(sum(assessed)),'unknown':int(sum(~assessed)),'coverage':float(np.mean(assessed)),
        'per_class':per_class,
        'assessed_confusion_matrix':confusion_matrix(targets[assessed],raw[assessed],labels=[0,1]).tolist(),
        'assessed_accuracy':float(accuracy_score(targets[assessed],raw[assessed])) if any(assessed) else None,
        'normal_false_corrections':int(sum(t==0 and state=='SHALLOW' for t,state in zip(targets,states))),
        'shallow_missed_as_clear':int(sum(t==1 and state=='REFERENCE_DEPTH' for t,state in zip(targets,states)))}


def passes(report,cfg):
    gate=cfg['development_screen']
    return (report['raw_macro_f1']>=gate['minimum_macro_f1'] and
        report['raw_normal_false_prediction_fraction']<=gate['maximum_normal_false_correction_fraction'] and
        all(c['coverage']>=gate['minimum_assessment_coverage_per_class'] for c in report['per_class'].values()) and
        report['assessed_accuracy'] is not None and report['assessed_accuracy']>=gate['minimum_assessed_accuracy'])


def candidates(cfg):
    return [{'id':('thigh' if len(names)==1 else 'knee_thigh')+f'_C{c:g}',
             'features':names,'C':c} for names in cfg['feature_sets'] for c in cfg['C_values']]


def recording_folds(rows):
    validate_rows(rows)
    for group in sorted({r['source_sha256'] for r in rows}):
        train=[r for r in rows if r['source_sha256']!=group]
        check=[(i,r) for i,r in enumerate(rows) if r['source_sha256']==group]
        validate_rows(train)
        assert not {r['source_sha256'] for r in train}&{r['source_sha256'] for _,r in check}
        yield train,check


def evaluate_candidate(rows,candidate,cfg):
    scores=[None]*len(rows)
    try:
        for training,held in recording_folds(rows):
            p=fit(training,candidate,cfg)
            for index,row in held:scores[index]=portable_score(row['features'],p)
        report=metrics(rows,scores)
        return {'candidate':candidate,'valid':True,'passed':passes(report,cfg),'metrics':report,'scores':scores}
    except ValueError as error:
        return {'candidate':candidate,'valid':False,'passed':False,'failure':str(error)}


def select(rows,cfg):
    compared=[evaluate_candidate(rows,candidate,cfg) for candidate in candidates(cfg)]
    valid=[r for r in compared if r['valid']]
    if not valid:raise ValueError('No candidate has evaluable whole-recording folds')
    def order(result):
        m=result['metrics'];c=result['candidate']
        return (-int(result['passed']),-m['raw_macro_f1'],m['normal_false_corrections'],
            -m['coverage'],len(c['features']),c['C'])
    chosen=sorted(valid,key=order)[0]
    return chosen,compared
