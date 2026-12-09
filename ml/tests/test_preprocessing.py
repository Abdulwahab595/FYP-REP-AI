import numpy as np
import pytest
from repai_curl.preprocessing import FEATURES, active_arm_sequence, fit_normalizer, normalize, resample_rep


def frames(times=(1000,1100,1400)):
    channels = [(20,150,30,50),(60,130,50,70),(90,100,80,90)]
    return [{"timestamp":t,"features":dict(zip(FEATURES, v))} for t,v in zip(times,channels)]


def test_interpolation_uses_time_not_sample_index():
    result = resample_rep(frames(), positions=5)
    np.testing.assert_allclose(result[:,0],[20,60,70,80,90])
    np.testing.assert_allclose(result[:,1],[150,130,120,110,100])
    assert result.dtype == np.float32


def test_default_shape_preserves_endpoints():
    result = resample_rep(frames())
    assert result.shape == (32,4)
    np.testing.assert_array_equal(result[0],[20,150,30,50])
    np.testing.assert_array_equal(result[-1],[90,100,80,90])


@pytest.mark.parametrize("times", [(1000,1000,1400),(1000,999,1400),(1000,float('nan'),1400)])
def test_rejects_invalid_timeline(times):
    with pytest.raises(ValueError):
        resample_rep(frames(times))


@pytest.mark.parametrize("value", [-1,181,float('nan'),float('inf')])
def test_rejects_invalid_angles(value):
    data=frames();data[1]["features"]["elbow_angle"]=value
    with pytest.raises(ValueError):
        resample_rep(data)


def test_missing_channel_is_not_filled_or_estimated():
    data=frames();del data[0]["features"]["right_elbow_angle"]
    with pytest.raises(KeyError):
        resample_rep(data)


def test_explicit_active_side_uses_matching_elbow_and_shoulder():
    values = resample_rep(frames())
    np.testing.assert_array_equal(active_arm_sequence(frames(),"left"),values[:,[0,2]])
    np.testing.assert_array_equal(active_arm_sequence(frames(),"right"),values[:,[1,3]])


def test_single_arm_preprocessing_does_not_require_inactive_arm():
    data=frames()
    for frame in data:
        del frame["features"]["right_elbow_angle"]
        del frame["features"]["right_shoulder_angle"]
    selected=active_arm_sequence(data,"left")
    assert selected.shape==(32,2)
    normalizer=fit_normalizer(selected[None,:,:])
    assert normalize(selected[None,:,:],normalizer).shape==(1,32,2)


@pytest.mark.parametrize("side", [None,"auto","largest_range","both"])
def test_unknown_side_is_not_guessed(side):
    with pytest.raises(ValueError,match="explicitly"):
        active_arm_sequence(frames(),side)


def test_normalization_does_not_erase_range_difference():
    wide=np.tile(np.linspace(20,160,32)[:,None],(1,4))
    narrow=np.tile(np.linspace(80,100,32)[:,None],(1,4))
    normalizer=fit_normalizer(np.array([wide,narrow]))
    values=normalize(np.array([wide,narrow]),normalizer)
    assert np.ptp(values[0,:,0])/np.ptp(values[1,:,0]) == pytest.approx(7.0,rel=1e-6)


def test_fitted_constants_do_not_change_when_evaluation_values_change():
    training=np.stack([resample_rep(frames())])
    normalizer=fit_normalizer(training)
    means=list(normalizer["mean"])
    normalize(np.full((1,32,4),180.0),normalizer)
    assert normalizer["mean"]==means


def test_constant_training_channel_has_safe_scale():
    normalizer=fit_normalizer(np.full((2,32,4),90.0))
    assert normalizer["std"]==[1.0]*4
    np.testing.assert_array_equal(normalize(np.full((1,32,4),90.0),normalizer),0)
