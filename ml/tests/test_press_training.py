import copy

import numpy as np
import pytest

from repai_press.training import (check_rows,export_logistic,exported_logit,exported_score,
    fit,grouped_cross_validation,margin_state,recording_weights,select_candidate)


CANDIDATE={'id':'lr','kind':'logistic_regression','features':['avg_elbow_p90_deg'],'C':1.0}


def examples():
    rows=[]
    for target in (0,1):
        for group in range(3):
            for rep,offset in enumerate((-2.,2.),1):
                rows.append({'recording_id':f'{target}-{group}','source_sha256':f'source-{target}-{group}',
                    'split':'train','rep_index':rep,'label_id':target,
                    'avg_elbow_p90_deg':(148. if target==0 else 105.)+group+offset})
    return rows


def test_duplicate_recording_across_roles_is_rejected():
    rows=examples()
    leaked=copy.deepcopy(rows[0]);leaked['recording_id']='renamed-copy';leaked['split']='validation'
    with pytest.raises(ValueError,match='source_recording_leakage'):
        check_rows(rows+[leaked])


def test_duplicate_rep_cannot_inflate_sample_count():
    rows=examples()
    with pytest.raises(ValueError,match='duplicate_rep_key'):
        check_rows(rows+[copy.deepcopy(rows[0])])


def test_recording_and_class_weights_resist_extra_rep_imbalance():
    rows=examples()
    for rep in (3,4,5):
        row=copy.deepcopy(rows[0]);row['rep_index']=rep;rows.append(row)
    weights=recording_weights(rows)
    totals={source:float(weights[[r['source_sha256']==source for r in rows]].sum())
            for source in {r['source_sha256'] for r in rows}}
    assert len(set(round(v,10) for v in totals.values()))==1
    for label in (0,1):
        assert weights[[r['label_id']==label for r in rows]].sum()==pytest.approx(len(rows)/2)


@pytest.mark.parametrize('role',['validation','test'])
def test_default_fitting_rejects_non_training_roles(role):
    rows=examples();rows[0]['split']=role
    with pytest.raises(ValueError,match='non_fitting_partition'):
        fit(rows,CANDIDATE,417)


def test_cross_validation_never_shares_source_recordings():
    result=grouped_cross_validation(examples(),CANDIDATE,417,3)
    for fold in result['folds']:
        assert not set(fold['fit_recordings'])&set(fold['check_recordings'])
    assert result['pooled_oof_metrics']['examples']==12


def test_export_matches_estimator_and_error_direction():
    fitted=fit(examples(),CANDIDATE,417)
    model=export_logistic(fitted)
    grid=np.linspace(0,180,1801)
    expected=fitted['estimator'].predict_proba(fitted['scaler'].transform(grid[:,None]))[:,1]
    actual=[exported_score(model,[float(x)]) for x in grid]
    np.testing.assert_allclose(actual,expected,rtol=0,atol=1e-12)
    assert model['coefficients'][0]<0
    assert exported_score(model,[95])>exported_score(model,[150])


@pytest.mark.parametrize('value',[float('nan'),float('inf'),-1.,181.])
def test_export_rejects_unsupported_numeric_inputs(value):
    model=export_logistic(fit(examples(),CANDIDATE,417))
    with pytest.raises(ValueError):exported_logit(model,[value])


def test_borderline_score_is_unknown():
    assert margin_state(.5)=='UNKNOWN'
    assert margin_state(.2)=='REFERENCE_EXTENSION'
    assert margin_state(.8)=='INCOMPLETE_EXTENSION'


def test_selection_does_not_consult_test_scores():
    def item(index,validation_score,test_score):
        return {'candidate':dict(CANDIDATE,id=str(index)),'preference_index':index,
            'validation_metrics':{'recording_balanced_macro_f1':validation_score,'false_corrections':0},
            'grouped_cv':{'pooled_oof_metrics':{'recording_balanced_macro_f1':.9}},
            'test_metrics':{'accuracy':test_score}}
    a=item(0,.95,.2);b=item(1,.8,1.)
    assert select_candidate([a,b]) is a
