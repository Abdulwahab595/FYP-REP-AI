from copy import deepcopy
import numpy as np
import pytest
from repai_curl.legacy_transfer import PHONE_FEATURES, causal_average, phone_sequences, require_mobile_ready


def record():
    frames = []
    for index in range(9):
        angles = dict(zip(PHONE_FEATURES, [100+index, 120+index, 20+index, 40+index]))
        landmarks = [{'index': j, 'visibility': .99 if j % 2 == 0 else .1, 'presence': .99} for j in [11,12,13,14,15,16,23,24]]
        frames.append({'observation': {'timestamp_ms': index*100,
            'normalized_angles': angles, 'pixel_scaled_angles': {k:v+1 for k,v in angles.items()}, 'landmarks': landmarks}})
    return {'schema_version':'curl-coach-v1', 'active_arm':'right', 'session_id':'test', 'frames':frames,
        'reps':[{'active_arm':'right','session_id':'test','returned':{'cycle_id':1,'status':'RESOLVED',
            'observed_cycle':{'status':'COMPLETED','start_ms':400},'return_timestamp_ms':800}}]}


def test_average_is_causal_and_bounded_to_five_frames():
    values = np.repeat(np.arange(8, dtype=float)[:,None], 4, axis=1)
    result = causal_average(values)
    assert result[0,0] == 0 and result[4,0] == 2 and result[7,0] == 5
    changed = values.copy(); changed[-1] = 999
    np.testing.assert_array_equal(causal_average(changed)[:-1], result[:-1])


@pytest.mark.parametrize('values', [[], [[1,2]], [[1,2,np.nan,4]], [[1,2,np.inf,4]]])
def test_missing_or_nonfinite_angles_are_not_imputed(values):
    with pytest.raises(ValueError):
        causal_average(values)


def test_phone_uses_full_preceding_session_and_preserves_original_side_channels():
    source = record(); before = deepcopy(source)
    values, rows, excluded = phone_sequences(source, positions=3)
    assert values.shape == (1,3,4) and not excluded
    # At 400 ms the available full-session five-frame mean is 102, not 104.
    np.testing.assert_array_equal(values[0,0], [102,122,22,42])
    np.testing.assert_array_equal(values[0,-1], [106,126,26,46])
    assert rows[0]['selected_joint_strong_fraction'] == 1
    assert rows[0]['opposite_joint_basic_fraction'] == 0
    assert source == before
    source['active_arm'] = 'left'; source['reps'][0]['active_arm'] = 'left'
    left_values, left_rows, _ = phone_sequences(source, positions=3)
    np.testing.assert_array_equal(left_values, values)  # Never silently swap the old representation.
    assert left_rows[0]['selected_joint_strong_fraction'] == 0


def test_unresolved_return_is_excluded_not_fabricated():
    source = record(); source['reps'][0]['returned'].update(status='UNKNOWN',return_timestamp_ms=None)
    values, rows, excluded = phone_sequences(source)
    assert values.shape == (0,32,4) and not rows
    assert excluded == [{'cycle_id':1, 'reason':'unresolved_return'}]


@pytest.mark.parametrize('failure', ['timestamp', 'boundary', 'provenance', 'null_angle'])
def test_corrupt_phone_inputs_fail_closed(failure):
    source = record()
    if failure == 'timestamp': source['frames'][2]['observation']['timestamp_ms'] = 100
    elif failure == 'boundary': source['reps'][0]['returned']['return_timestamp_ms'] = 850
    elif failure == 'provenance': source['reps'][0]['session_id'] = 'another-session'
    else: source['frames'][0]['observation']['normalized_angles']['left_elbow'] = None
    with pytest.raises(ValueError):
        phone_sequences(source)


def test_research_output_cannot_authorize_mobile_contract():
    review = [{'active_arm':'right','status':'reviewed','evidence':'documented source'}]
    with pytest.raises(ValueError, match='unapproved'):
        require_mobile_ready({'training_ready':False,'live_camera_compatibility_verified':True}, review)
    with pytest.raises(ValueError, match='unapproved'):
        require_mobile_ready({'training_ready':True,'live_camera_compatibility_verified':False}, review)
    with pytest.raises(ValueError, match='Working-arm'):
        require_mobile_ready({'training_ready':True,'live_camera_compatibility_verified':True}, [{'active_arm':None}])
