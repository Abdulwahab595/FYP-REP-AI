import copy
import json
from pathlib import Path

import numpy as np
import pytest

from repai_squat.general import bottom_features, margin_state, portable_score
from repai_squat.general_training import fit, metrics, passes, recording_folds, sample_weights, validate_rows

CFG=json.loads((Path(__file__).parents[1]/'config/squat_general_v5.json').read_text())

def frames():
    return [{'time_ms':t,'width':480,'height':640,'landmarks':[
        [24,.4,.5,0.,.99,.99],[26,.6,.65,0.,.99,.99],[28,.4,.8,0.,.99,.99]]}
        for t in range(0,1001,100)]

EVENT={'status':'COMPLETED','start_ms':0,'bottom_ms':500,'end_ms':1000}

def rows():
    return [{'key':f'{y}_{g}_{i}','recording_id':f'{y}_{g}','source_sha256':f'sha_{y}_{g}',
        'domain':'source_A' if g<2 else 'source_B','role':'development','target':y,
        'features':{'bottom_thigh_vertical_fraction':(-.1 if y==0 else .6)+i*.01,
                    'bottom_knee_median_deg':(75 if y==0 else 125)+i}}
        for y in (0,1) for g in range(4) for i in range(g+1)]

def test_known_bottom_geometry_and_pixel_aspect_are_preserved_under_resize_and_mirror():
    result=bottom_features(frames(),EVENT,'right',CFG['quality'])
    assert result['eligible']
    assert result['features']==pytest.approx({'bottom_thigh_vertical_fraction':2**-.5,'bottom_knee_median_deg':90.})
    for mode in ('resize','mirror','other_side'):
        changed=copy.deepcopy(frames())
        side='right'
        for f in changed:
            if mode=='resize':f['width']*=3;f['height']*=3
            if mode=='mirror':
                for point in f['landmarks']:point[1]=1-point[1]
            if mode=='other_side':
                for point in f['landmarks']:point[0]-=1
                side='left'
        assert bottom_features(changed,EVENT,side,CFG['quality'])['features']==pytest.approx(result['features'])


def test_later_motion_cannot_change_a_completed_cycle_feature():
    original=bottom_features(frames(),EVENT,'right',CFG['quality'])
    later=copy.deepcopy(frames()[-1]);later['time_ms']=1100;later['landmarks'][0][2]=.1
    assert bottom_features(frames()+[later],EVENT,'right',CFG['quality'])==original


@pytest.mark.parametrize('mode',['missing_start','duplicate_joint','time_repeated','geometry','hidden_bottom','gap','not_completed'])
def test_bad_measurements_never_become_clear_features(mode):
    data=frames();event=dict(EVENT)
    if mode=='missing_start':data=data[1:]
    elif mode=='duplicate_joint':data[4]['landmarks'].append(data[4]['landmarks'][0][:])
    elif mode=='time_repeated':data[4]['time_ms']=data[3]['time_ms']
    elif mode=='geometry':data[4]['width']=360
    elif mode=='hidden_bottom':
        for f in data[3:8]:f['landmarks'][0][4]=.1
    elif mode=='gap':data=data[:2]+data[8:]
    else:event['status']='INCOMPLETE'
    result=bottom_features(data,event,'right',CFG['quality'])
    assert not result['eligible'] and result['features'] is None and result['reasons']


def test_uncertainty_boundaries_and_coverage_are_not_counted_as_clear_results():
    assert [margin_state(v) for v in (0,.2,.2001,.5,.7999,.8,1)]==[
        'REFERENCE_DEPTH','REFERENCE_DEPTH','UNKNOWN','UNKNOWN','UNKNOWN','SHALLOW','SHALLOW']
    for v in (-.1,1.1,float('nan')):
        with pytest.raises(ValueError):margin_state(v)
    data=[rows()[0],rows()[-1],{**rows()[-1],'key':'borderline'}]
    report=metrics(data,[.1,.9,.6])
    assert report['raw_accuracy']==1
    assert report['assessed']==2 and report['unknown']==1
    assert report['per_class']['1']['coverage']==.5
    assert not passes(report,CFG)
    assert json.loads(json.dumps(report,allow_nan=False))==report


def test_fold_sources_are_disjoint_and_copied_or_challenge_rows_cannot_fit():
    data=rows()
    for train,held in recording_folds(data):
        assert {r['source_sha256'] for r in train}.isdisjoint({r['source_sha256'] for _,r in held})
    with pytest.raises(ValueError,match='Duplicate'):
        validate_rows(data+[data[0]])
    bad=copy.deepcopy(data);bad[0]['role']='challenge'
    with pytest.raises(ValueError,match='development'):
        validate_rows(bad)
    copied={**data[0],'key':'new_id','recording_id':'renamed_video'}
    with pytest.raises(ValueError,match='Repeated source'):
        validate_rows(data+[copied])


def test_weights_balance_classes_and_domains_without_repeating_small_recordings():
    data=rows();weights=sample_weights(data)
    assert sum(weights)==pytest.approx(len(data))
    for y in (0,1):
        assert sum(w for row,w in zip(data,weights) if row['target']==y)==pytest.approx(len(data)/2)
        for domain in ('source_A','source_B'):
            assert sum(w for row,w in zip(data,weights) if row['target']==y and row['domain']==domain)==pytest.approx(len(data)/4)


def test_scaler_is_fitted_on_training_rows_and_portable_direction_is_physical():
    data=rows();candidate={'features':['bottom_thigh_vertical_fraction'],'C':4.}
    p=fit(data,candidate,CFG)
    weights=sample_weights(data)
    assert p['means'][0]==pytest.approx(np.average([r['features']['bottom_thigh_vertical_fraction'] for r in data],weights=weights))
    assert p['coefficients'][0]>0
    assert portable_score({'bottom_thigh_vertical_fraction':-.1},p)<.2
    assert portable_score({'bottom_thigh_vertical_fraction':.6},p)>.8
    with pytest.raises(ValueError):portable_score({'bottom_thigh_vertical_fraction':float('nan')},p)
