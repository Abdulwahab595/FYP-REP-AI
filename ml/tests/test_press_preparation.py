import copy

import pytest

from repai_press.preparation import cycle_features, measure_frame


def pose_frame(width=360,height=640):
    # Shoulder/elbow/wrist rays are perpendicular in pixels but not in raw
    # normalized x/y. This catches the portrait-aspect-ratio angle bug.
    points=[[.5,.5,0.,.99,.99] for _ in range(33)]
    for index,(x,y) in {11:(140,180),13:(80,240),15:(140,300),
                        12:(220,180),14:(280,240),16:(220,300),
                        23:(140,420),24:(220,420)}.items():
        points[index][:2]=[x/360,y/640]
    return {'time_ms':0,'width':width,'height':height,'landmarks':points}


def test_portrait_pixel_aspect_ratio_produces_right_angles():
    m=measure_frame(pose_frame())
    assert m['valid']
    assert m['left_elbow_deg']==pytest.approx(90)
    assert m['right_elbow_deg']==pytest.approx(90)


def test_geometry_is_invariant_to_uniform_image_resize():
    a=measure_frame(pose_frame())
    b=measure_frame(pose_frame(720,1280))
    for key in ('left_elbow_deg','right_elbow_deg','left_shoulder_deg',
                'right_shoulder_deg','wrist_height_torso_units'):
        assert a[key]==pytest.approx(b[key])


def test_hidden_working_wrist_is_not_substituted_or_scored():
    f=pose_frame()
    f['landmarks'][15][3]=.15
    m=measure_frame(f)
    assert not m['valid']
    assert m['reasons']==['low_joint_confidence']
    assert 'left_elbow_deg' not in m


@pytest.mark.parametrize('value',[1.2,float('nan')])
def test_out_of_frame_or_nonfinite_wrist_is_unassessed(value):
    f=pose_frame()
    f['landmarks'][16][0]=value
    m=measure_frame(f)
    assert not m['valid']
    assert m['reasons']==['invalid_or_out_of_frame_landmarks']


def test_collapsed_joint_geometry_is_rejected():
    f=pose_frame()
    f['landmarks'][13]=copy.deepcopy(f['landmarks'][11])
    m=measure_frame(f)
    assert not m['valid']
    assert m['reasons']==['degenerate_joint_geometry']


def test_incomplete_annotation_cannot_become_a_training_example():
    result=cycle_features([],{'status':'REVIEW_REQUIRED','reasons':['unobserved_lower_position']})
    assert not result['eligible'] and result['values'] is None


def measurements():
    return [{'time_ms':i*125,'valid':True,'left_elbow_deg':angle,'right_elbow_deg':angle,
             'left_shoulder_deg':100.,'right_shoulder_deg':100.,
             'wrist_height_torso_units':.6,'minimum_confidence':.99}
            for i,angle in enumerate((80.,90.,120.,150.,140.,110.,90.,80.))]


def test_complete_cycle_statistics_use_linear_percentiles():
    result=cycle_features(measurements(),{'status':'COMPLETED','start_index':0,'end_index':7})
    assert result['eligible']
    assert result['values']['avg_elbow_p90_deg']==pytest.approx(143.)
    assert result['values']['worst_arm_elbow_p90_deg']==pytest.approx(143.)
    assert result['values']['elbow_asymmetry_p90_deg']==0


def test_cycle_with_missing_tracking_interval_is_not_training_eligible():
    rows=measurements()
    for row in rows[4:]:
        row['time_ms']+=1000
    result=cycle_features(rows,{'status':'COMPLETED','start_index':0,'end_index':7})
    assert not result['eligible']
    assert 'tracking_gap' in result['reasons']
