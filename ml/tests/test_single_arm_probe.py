from copy import deepcopy
import numpy as np
import pytest
from repai_curl.single_arm_probe import channel_training_views, selected_sequences, phone_case


def observations():
    return [{'timestamp_ms':i*100,
             'normalized_angles':{'right_elbow':120+i,'right_shoulder':20+i},
             'landmarks':[{'index':j,'x':.5,'y':.5,'visibility':.99,'presence':.99} for j in [12,14,16,24]]}
            for i in range(9)]


def windows():
    return [{'cycle_id':1,'status':'RESOLVED','start_ms':400,'end_ms':800}]


def test_pooled_views_preserve_rep_weight_labels_and_recorded_values():
    source = np.arange(3*32*4).reshape(3,32,4)
    y = np.array(['correct','elbow_moving','partial_range'])
    X, labels, weights = channel_training_views(source,y,'pooled_saved_views')
    np.testing.assert_array_equal(X[:3],source[:,:,[0,2]])
    np.testing.assert_array_equal(X[3:],source[:,:,[1,3]])
    np.testing.assert_array_equal(labels,np.concatenate([y,y]))
    np.testing.assert_array_equal(weights[:3]+weights[3:],np.ones(3))
    assert weights.sum() == 3  # Never claim six independent repetitions.


def test_separate_variants_do_not_choose_larger_range_or_infer_active_side():
    X=np.zeros((2,32,4)); X[:,:,1]=np.arange(32); X[:,:,3]=99
    left,_,_=channel_training_views(X,['a','b'],'saved_left')
    right,_,_=channel_training_views(X,['a','b'],'saved_right')
    assert np.all(left==0) and np.all(right[:,:,1]==99)


def test_live_features_ignore_missing_and_invalid_opposite_arm():
    raw=observations(); before=deepcopy(raw)
    X,rows,_=selected_sequences(raw,windows(),'right',positions=3)
    for o in raw:
        o['normalized_angles'].update(left_elbow=float('nan'),left_shoulder=None)
        o['landmarks'].append({'index':13,'visibility':None,'presence':None})
    other,other_rows,_=selected_sequences(raw,windows(),'right',positions=3)
    np.testing.assert_array_equal(X,other)
    assert rows==other_rows and before[0]['normalized_angles']=={'right_elbow':120,'right_shoulder':20}
    np.testing.assert_array_equal(X[0,0],[122,22])  # Smoothing includes pre-window frames.


def test_future_frame_cannot_change_earlier_interpolated_input():
    raw=observations(); original,_,_=selected_sequences(raw,windows(),'right',positions=3)
    raw[-1]['normalized_angles']['right_elbow']=30
    changed,_,_=selected_sequences(raw,windows(),'right',positions=3)
    np.testing.assert_array_equal(changed[0,:-1],original[0,:-1])


def test_quality_checks_include_smoothing_history_and_view_caution():
    raw=observations(); raw[1]['landmarks'][0]['visibility']=.7
    _,rows,_=selected_sequences(raw,windows(),'right')
    assert not rows[0]['two_angle_quality_screen_passes']
    assert rows[0]['basic_selected_joints_including_history']
    raw=observations(); w=windows(); w[0]['view_caution']=True
    _,rows,_=selected_sequences(raw,w,'right')
    assert not rows[0]['two_angle_quality_screen_passes']


@pytest.mark.parametrize('coordinate',[None,float('nan'),1.01,-.01])
def test_high_confidence_out_of_frame_or_missing_geometry_is_not_eligible(coordinate):
    raw=observations(); raw[1]['landmarks'][0]['x']=coordinate
    _,rows,_=selected_sequences(raw,windows(),'right')
    assert rows[0]['strong_selected_joints_including_history']
    assert not rows[0]['selected_joints_in_frame_including_history']
    assert not rows[0]['two_angle_quality_screen_passes']


def test_explicit_left_selection_uses_left_values_and_joints_only():
    right=observations(); left=deepcopy(right)
    for o in left:
        o['normalized_angles']={k.replace('right','left'):v for k,v in o['normalized_angles'].items()}
        for joint in o['landmarks']:joint['index']-=1
    expected,_,_=selected_sequences(right,windows(),'right')
    actual,rows,_=selected_sequences(left,windows(),'left')
    np.testing.assert_array_equal(expected,actual)
    assert rows[0]['two_angle_quality_screen_passes']


def test_unknown_window_is_excluded_without_inventing_endpoint():
    w=windows();w[0].update(status='UNKNOWN',end_ms=None)
    X,rows,excluded=selected_sequences(observations(),w,'right')
    assert X.shape==(0,32,2) and not rows and excluded[0]['reason']=='unresolved_return'


@pytest.mark.parametrize('failure',['time','angle','boundary','side'])
def test_invalid_selected_evidence_fails_closed(failure):
    raw=observations();w=windows();side='right'
    if failure=='time': raw[3]['timestamp_ms']=200
    if failure=='angle': raw[2]['normalized_angles']['right_elbow']=None
    if failure=='boundary': w[0]['end_ms']=850
    if failure=='side': side='unknown'
    with pytest.raises(ValueError):selected_sequences(raw,w,side)


def test_phone_rep_identity_cannot_cross_session():
    record={'schema_version':'curl-coach-v1','session_id':'one','active_arm':'right',
            'reps':[{'session_id':'other','active_arm':'right'}]}
    with pytest.raises(ValueError,match='another session'):phone_case(record)
