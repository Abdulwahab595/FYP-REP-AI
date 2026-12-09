"""Properties of the experimental bottom-local geometry; no deployment claim."""
import copy
import importlib.util
from pathlib import Path

import numpy as np

TOOL=Path(__file__).resolve().parents[1]/'tools/explore_squat_depth_v2.py'
SPEC=importlib.util.spec_from_file_location('squat_v2_experiment',TOOL)
MODULE=importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


def frame(time,confidence=.99):
    return {'time_ms':time,'width':480,'height':640,'landmarks':[
        [24,.4,.5,0.,confidence,confidence],
        [26,.6,.65,0.,confidence,confidence],
        [28,.4,.85,0.,confidence,confidence]]}


EVENT={'start_ms':0,'bottom_ms':500,'end_ms':1000}


def test_geometry_is_invariant_to_uniform_image_scaling_and_horizontal_mirroring():
    source=[frame(t) for t in (350,500,650)]
    expected=MODULE.bottom_features(source,EVENT,'right')
    larger=copy.deepcopy(source)
    for f in larger:f['width']*=3;f['height']*=3
    mirror=copy.deepcopy(source)
    for f in mirror:
        for p in f['landmarks']:p[1]=1-p[1]
    np.testing.assert_allclose(expected,MODULE.bottom_features(larger,EVENT,'right'),atol=1e-12)
    np.testing.assert_allclose(expected,MODULE.bottom_features(mirror,EVENT,'right'),atol=1e-12)


def test_unrelated_standing_or_future_samples_cannot_change_bottom_features():
    source=[frame(t) for t in (350,500,650)]
    expected=MODULE.bottom_features(source,EVENT,'right')
    extra=frame(1100);extra['landmarks'][0][2]=.1
    np.testing.assert_allclose(expected,MODULE.bottom_features([frame(0)]+source+[frame(1000),extra],EVENT,'right'))


def test_missing_or_low_confidence_bottom_evidence_remains_unavailable():
    assert MODULE.bottom_features([frame(350),frame(500)],EVENT,'right') is None
    assert MODULE.bottom_features([frame(350),frame(500,.79),frame(650)],EVENT,'right') is None
    assert MODULE.bottom_features([frame(350),frame(500),frame(650)],EVENT,'left') is None


def test_exact_confidence_boundary_is_consistent_with_frozen_quality_gate():
    assert MODULE.bottom_features([frame(t,.8) for t in (350,500,650)],EVENT,'right') is not None


def test_out_of_frame_or_collapsed_bones_are_not_used():
    points=[frame(t) for t in (350,500,650)]
    bad=copy.deepcopy(points)
    bad[1]['landmarks'][0][1]=1.2
    assert MODULE.bottom_features(bad,EVENT,'right') is None
    bad=copy.deepcopy(points)
    bad[1]['landmarks'][0][1:3]=bad[1]['landmarks'][1][1:3]
    assert MODULE.bottom_features(bad,EVENT,'right') is None
