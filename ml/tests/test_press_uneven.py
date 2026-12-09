import copy

import pytest

from repai_press.uneven import cycle_features


def frame(time, left_wrist=(140, 300), right_wrist=(220, 300), width=360, height=640):
    points = [[.5, .5, 0., .99, .99] for _ in range(33)]
    for index, (x, y) in {11: (140, 180), 13: (80, 240), 15: left_wrist,
                          12: (220, 180), 14: (280, 240), 16: right_wrist,
                          23: (140, 420), 24: (220, 420)}.items():
        points[index][:2] = [x/360, y/640]
    return {"time_ms": time, "width": width, "height": height, "landmarks": points}


def rows():
    # Left elbow is 90 degrees. The changed right wrist gives a 45-degree elbow.
    return [frame(i*125, right_wrist=(220, 240)) for i in range(8)]


def test_actual_paired_geometry_gives_known_asymmetry_and_ignores_uniform_resize():
    a = cycle_features(rows(), 0, 875)
    assert a["eligible"]
    assert a["values"]["elbow_asymmetry_p90_deg"] == pytest.approx(45.)
    assert a["values"]["shoulder_asymmetry_p90_deg"] == pytest.approx(0.)
    larger = [dict(row, width=720, height=1280) for row in rows()]
    assert cycle_features(larger, 0, 875)["values"] == pytest.approx(a["values"])


def test_swapping_the_working_side_does_not_change_the_features():
    mirrored = copy.deepcopy(rows())
    for row in mirrored:
        points = row["landmarks"]
        for left, right in ((11, 12), (13, 14), (15, 16), (23, 24)):
            points[left], points[right] = points[right], points[left]
        for point in points:
            point[0] = 1-point[0]
    assert cycle_features(mirrored, 0, 875)["values"] == pytest.approx(cycle_features(rows(), 0, 875)["values"])


def test_synchronous_symmetric_angles_have_zero_differences():
    result = cycle_features([frame(i*125) for i in range(8)], 0, 875)
    assert result["eligible"]
    assert result["values"] == pytest.approx({"elbow_asymmetry_p90_deg": 0., "shoulder_asymmetry_p90_deg": 0.})


def test_a_hidden_wrist_does_not_turn_into_a_symmetric_or_uneven_label():
    sequence = rows()
    sequence[4]["landmarks"][15][3] = .2
    result = cycle_features(sequence, 0, 875)
    assert not result["eligible"]
    assert result["values"] is None


@pytest.mark.parametrize("mode", ["missing_start", "missing_end", "gap", "repeated_time", "geometry"])
def test_unreliable_windows_are_rejected(mode):
    sequence = rows()
    start, end = 0, 875
    if mode == "missing_start": start = 1
    elif mode == "missing_end": end = 876
    elif mode == "gap":
        for row in sequence[4:]: row["time_ms"] += 1000
        end += 1000
    elif mode == "repeated_time": sequence[4]["time_ms"] = sequence[3]["time_ms"]
    else: sequence[4]["width"] = 720
    result = cycle_features(sequence, start, end)
    assert not result["eligible"] and result["values"] is None
