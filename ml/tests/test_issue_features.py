from copy import deepcopy
import numpy as np
import pytest
from repai_curl.issue_features import summary_feature, observed_issue_feature


def fixture():
    observations = [{'timestamp_ms':i*100,'normalized_angles':{'right_elbow':v,'right_shoulder':10+i},
        'landmarks':[{'index':j,'x':.5,'y':.5,'visibility':.99,'presence':.99} for j in [12,14,16,24]]}
        for i,v in enumerate([170,170,160,140,100,60,40,60,90,110,130,130])]
    return observations,{'cycle_id':1,'status':'RESOLVED','start_ms':400,'end_ms':1100}


def test_extension_ignores_fully_straight_start_and_uses_observed_return():
    assert summary_feature([180,150,90,30,60,90,120,120],'incomplete_extension') == pytest.approx(120)
    assert summary_feature([160,100,60,30],'incomplete_extension') is None


def test_upper_arm_feature_ignores_offset_and_sample_order():
    a = np.array([3,4,5,9,13,15,9,6])
    before = summary_feature(a,'upper_arm_movement')
    assert before == pytest.approx(summary_feature(a+30,'upper_arm_movement'))
    assert before == pytest.approx(summary_feature(a[::-1],'upper_arm_movement'))


def test_each_issue_uses_its_required_joints_and_angles_only():
    observations,window = fixture()
    before = observed_issue_feature(observations,window,'right','upper_arm_movement')
    for o in observations:
        o['normalized_angles']['right_elbow'] = None
        o['normalized_angles']['left_shoulder'] = float('nan')
        o['landmarks'] = [j for j in o['landmarks'] if j['index']!=16]
    assert observed_issue_feature(observations,window,'right','upper_arm_movement') == before
    failed = observed_issue_feature(observations,window,'right','incomplete_extension')
    assert failed['feature'] is None and not failed['quality_screen_passes']


def test_extension_does_not_use_hip_or_shoulder_angle():
    observations,window = fixture()
    before = observed_issue_feature(observations,window,'right','incomplete_extension')
    for o in observations:
        o['normalized_angles'].pop('right_shoulder')
        o['landmarks'] = [j for j in o['landmarks'] if j['index']!=24]
    assert observed_issue_feature(observations,window,'right','incomplete_extension') == before


def test_pre_window_wrist_failure_only_blocks_extension():
    observations,window = fixture()
    observations[1]['landmarks'][2]['visibility'] = .79
    extension = observed_issue_feature(observations,window,'right','incomplete_extension')
    movement = observed_issue_feature(observations,window,'right','upper_arm_movement')
    assert extension['feature'] is not None and not extension['quality_screen_passes']
    assert movement['quality_screen_passes']


@pytest.mark.parametrize('failure',['gap','view','geometry','unresolved','invalid_angle'])
def test_uncertainty_never_becomes_an_eligible_negative(failure):
    observations,window = fixture()
    if failure=='gap':
        for o in observations[6:]:o['timestamp_ms']+=600
        window['end_ms']+=600
    if failure=='view':window['view_caution']=True
    if failure=='geometry':observations[1]['landmarks'][0]['x']=1.1
    if failure=='unresolved':window.update(status='UNKNOWN',end_ms=None)
    if failure=='invalid_angle':observations[1]['normalized_angles']['right_elbow']=None
    r=observed_issue_feature(observations,window,'right','incomplete_extension')
    assert not r['quality_screen_passes'] and r['reasons']
    if failure in ('unresolved','invalid_angle'):assert r['feature'] is None


def test_left_arm_matches_when_selected_data_are_mirrored_in_identity():
    observations,window = fixture()
    expected = observed_issue_feature(observations,window,'right','upper_arm_movement')
    left = deepcopy(observations)
    for o in left:
        o['normalized_angles']={k.replace('right','left'):v for k,v in o['normalized_angles'].items()}
        for j in o['landmarks']:j['index']-=1
    actual = observed_issue_feature(left,window,'left','upper_arm_movement')
    assert actual['feature']==expected['feature'] and actual['quality_screen_passes']


def test_window_features_match_independent_full_session_smoothing():
    observations,window=fixture()
    values=np.array([o['normalized_angles']['right_elbow'] for o in observations])
    means=np.array([values[max(0,i-4):i+1].mean() for i in range(len(values))])
    interpolated=np.interp(np.linspace(400,1100,32),np.arange(4,12)*100,means[4:]).astype(np.float32)
    actual=observed_issue_feature(observations,window,'right','incomplete_extension')
    assert actual['feature']==summary_feature(interpolated,'incomplete_extension')
