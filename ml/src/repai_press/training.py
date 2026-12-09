"""Small, recording-grouped classifier comparison and portable model arithmetic."""
from __future__ import annotations

from collections import Counter
import math
import warnings

import numpy as np
from sklearn.exceptions import ConvergenceWarning
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import accuracy_score, confusion_matrix, f1_score, precision_score, recall_score
from sklearn.model_selection import StratifiedGroupKFold
from sklearn.preprocessing import StandardScaler
from sklearn.svm import LinearSVC
from sklearn.tree import DecisionTreeClassifier


def check_rows(rows):
    identities={};sources={};keys=set()
    for row in rows:
        key=(row['recording_id'],row['rep_index'])
        if key in keys:
            raise ValueError('duplicate_rep_key')
        keys.add(key)
        source=row['source_sha256'];split=row['split'];recording=row['recording_id']
        if split not in ('train','validation','test') or row['label_id'] not in (0,1):
            raise ValueError('invalid_split_or_label')
        if source in sources and sources[source]!=(split,recording,row['label_id']):
            raise ValueError('source_recording_leakage_or_label_conflict')
        if recording in identities and identities[recording]!=source:
            raise ValueError('recording_identity_changed')
        identities[recording]=source
        sources[source]=(split,recording,row['label_id'])


def recording_weights(rows,balance_classes=True):
    check_rows(rows)
    counts=Counter(r['source_sha256'] for r in rows)
    labels={r['source_sha256']:r['label_id'] for r in rows}
    per_class=Counter(labels.values())
    if balance_classes and set(per_class)!={0,1}:
        raise ValueError('two_classes_required_for_fitting')
    if balance_classes:
        return np.array([len(rows)/(2*per_class[r['label_id']]*counts[r['source_sha256']]) for r in rows])
    return np.array([len(rows)/(len(counts)*counts[r['source_sha256']]) for r in rows])


def matrix(rows,names):
    if not rows:
        raise ValueError('no_examples')
    values=np.array([[r[n] for n in names] for r in rows],dtype=float)
    if not np.isfinite(values).all():
        raise ValueError('nonfinite_model_input')
    return values


def fit(rows,candidate,seed,allowed_splits=('train',)):
    if any(r['split'] not in allowed_splits for r in rows):
        raise ValueError('non_fitting_partition_used_for_fit')
    check_rows(rows)
    names=candidate['features'];X=matrix(rows,names)
    y=np.array([r['label_id'] for r in rows])
    weights=recording_weights(rows)
    scaler=StandardScaler().fit(X,sample_weight=weights)
    if np.any(scaler.var_<=0):
        raise ValueError('constant_input_feature')
    kind=candidate['kind']
    if kind=='logistic_regression':
        estimator=LogisticRegression(C=candidate['C'],solver='lbfgs',max_iter=2000,tol=1e-10,random_state=seed)
    elif kind=='linear_svm':
        estimator=LinearSVC(C=candidate['C'],dual=False,max_iter=10000,tol=1e-10,random_state=seed)
    elif kind=='decision_tree':
        equivalent=max(1,round(len(rows)/len({r['source_sha256'] for r in rows})))
        estimator=DecisionTreeClassifier(max_depth=candidate['max_depth'],
            min_samples_leaf=candidate['minimum_leaf_record_equivalent']*equivalent,random_state=seed)
    else:
        raise ValueError('unknown_candidate_kind')
    with warnings.catch_warnings():
        warnings.simplefilter('error',ConvergenceWarning)
        estimator.fit(scaler.transform(X),y,sample_weight=weights)
    return {'candidate':candidate,'scaler':scaler,'estimator':estimator,
            'fit_records':sorted({r['recording_id'] for r in rows}),'fit_rows':len(rows)}


def metrics(rows,predictions):
    if len(rows)!=len(predictions) or not rows:
        raise ValueError('invalid_evaluation_rows')
    y=np.array([r['label_id'] for r in rows]);p=np.asarray(predictions,dtype=int)
    weights=recording_weights(rows,balance_classes=False)
    by_record=[]
    for recording in sorted({r['recording_id'] for r in rows}):
        ids=[i for i,r in enumerate(rows) if r['recording_id']==recording]
        by_record.append({'recording_id':recording,'examples':len(ids),'target':int(y[ids[0]]),
                          'correct_predictions':int((y[ids]==p[ids]).sum()),
                          'accuracy':float(accuracy_score(y[ids],p[ids]))})
    return {'examples':len(rows),'recordings':len(by_record),'positive_class':'incomplete_overhead_extension',
            'confusion_matrix_labels':['correct_extension','incomplete_overhead_extension'],
            'confusion_matrix_rows':'intended_label','confusion_matrix_columns':'prediction',
            'confusion_matrix':confusion_matrix(y,p,labels=[0,1]).tolist(),
            'accuracy':float(accuracy_score(y,p)),
            'incomplete_precision':float(precision_score(y,p,zero_division=0)),
            'incomplete_recall':float(recall_score(y,p,zero_division=0)),
            'incomplete_f1':float(f1_score(y,p,zero_division=0)),
            'macro_f1':float(f1_score(y,p,average='macro',labels=[0,1],zero_division=0)),
            'recording_balanced_macro_f1':float(f1_score(y,p,average='macro',labels=[0,1],sample_weight=weights,zero_division=0)),
            'mean_recording_accuracy':float(np.mean([r['accuracy'] for r in by_record])),
            'false_corrections':int(((y==0)&(p==1)).sum()),'missed_incomplete_reps':int(((y==1)&(p==0)).sum()),
            'per_recording':by_record}


def predict(fitted,rows):
    X=matrix(rows,fitted['candidate']['features'])
    return fitted['estimator'].predict(fitted['scaler'].transform(X)).tolist()


def grouped_cross_validation(rows,candidate,seed,folds):
    if any(r['split']!='train' for r in rows):
        raise ValueError('cross_validation_accepts_train_partition_only')
    check_rows(rows)
    y=np.array([r['label_id'] for r in rows]);groups=np.array([r['source_sha256'] for r in rows])
    splitter=StratifiedGroupKFold(n_splits=folds,shuffle=True,random_state=seed)
    oof=np.full(len(rows),-1,dtype=int);results=[]
    for i,(fitting,checking) in enumerate(splitter.split(np.zeros(len(rows)),y,groups),1):
        a=[rows[j] for j in fitting];b=[rows[j] for j in checking]
        assert not {r['source_sha256'] for r in a}&{r['source_sha256'] for r in b}
        if {r['label_id'] for r in a}!={0,1} or {r['label_id'] for r in b}!={0,1}:
            raise ValueError('grouped_fold_missing_class')
        model=fit(a,candidate,seed)
        pp=predict(model,b);oof[checking]=pp
        results.append({'fold':i,'fit_recordings':model['fit_records'],
                        'check_recordings':sorted({r['recording_id'] for r in b}),
                        'metrics':metrics(b,pp)})
    assert np.all(oof>=0)
    return {'split_unit':'original_recording_sha256','folds':results,'pooled_oof_metrics':metrics(rows,oof)}


def select_candidate(comparisons):
    if not comparisons:
        raise ValueError('no_candidates')
    def rank(item):
        validation=item['validation_metrics']
        # Rounding avoids selecting more complex models due solely to floating
        # arithmetic differences in otherwise tied metric values.
        return (-round(validation['recording_balanced_macro_f1'],12),
                validation['false_corrections'],
                -round(item['grouped_cv']['pooled_oof_metrics']['recording_balanced_macro_f1'],12),
                len(item['candidate']['features']),item['preference_index'])
    return min(comparisons,key=rank)


def export_logistic(fitted):
    if fitted['candidate']['kind']!='logistic_regression':
        raise ValueError('selected_model_requires_separate_exporter')
    estimator=fitted['estimator'];scaler=fitted['scaler']
    assert estimator.classes_.tolist()==[0,1]
    coefficients=estimator.coef_[0].tolist()
    names=fitted['candidate']['features']
    if len(names)==1 and names[0] in ('avg_elbow_p90_deg','worst_arm_elbow_p90_deg') and coefficients[0]>=0:
        raise ValueError('unexpected_extension_model_direction')
    return {'model_type':'standardized_binary_logistic_regression',
            'feature_names':list(names),'means':scaler.mean_.tolist(),'scales':scaler.scale_.tolist(),
            'coefficients':coefficients,'intercept':float(estimator.intercept_[0]),
            'classes':['correct_extension','incomplete_overhead_extension'],
            'positive_class':'incomplete_overhead_extension',
            'score_interpretation':'uncalibrated_error_score; not a calibrated confidence probability',
            'formula':'sigmoid(intercept + sum(coefficients[i] * ((x[i] - means[i]) / scales[i])))'}


def exported_logit(artifact,values):
    names=artifact['feature_names']
    if len(values)!=len(names):
        raise ValueError('wrong_feature_count')
    total=float(artifact['intercept'])
    for name,value,mean,scale,coefficient in zip(names,values,artifact['means'],artifact['scales'],artifact['coefficients']):
        if not all(math.isfinite(float(x)) for x in (value,mean,scale,coefficient)) or scale<=0:
            raise ValueError('invalid_numeric_model_input')
        if name.endswith('_deg') and not 0<=value<=180:
            raise ValueError('angle_feature_outside_domain')
        total+=coefficient*((value-mean)/scale)
    if not math.isfinite(total):
        raise ValueError('nonfinite_logit')
    return total


def sigmoid(value):
    return 1/(1+math.exp(-value)) if value>=0 else math.exp(value)/(1+math.exp(value))


def exported_score(artifact,values):
    return sigmoid(exported_logit(artifact,values))


def margin_state(score,low=.2,high=.8):
    if not math.isfinite(score) or not 0<=score<=1 or not 0<low<.5<high<1:
        raise ValueError('invalid_margin_score')
    return 'INCOMPLETE_EXTENSION' if score>=high else 'REFERENCE_EXTENSION' if score<=low else 'UNKNOWN'
