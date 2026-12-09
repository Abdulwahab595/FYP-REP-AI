"""Paired-arm temporal measurements for the separate uneven-press assessment."""
from __future__ import annotations

import numpy as np

from .preparation import measure_frame

FEATURE_NAMES = ("elbow_asymmetry_p90_deg", "shoulder_asymmetry_p90_deg")


def cycle_features(frames, start_ms, end_ms, minimum_confidence=.6, maximum_gap_ms=350):
    """Use only observed completed-cycle bounds; invalid data never becomes zero asymmetry."""
    def bad(reason, samples=0):
        return {"eligible": False, "reasons": [reason], "values": None, "samples": samples}

    if start_ms < 0 or end_ms <= start_ms:
        return bad("invalid_cycle_bounds")
    window = [frame for frame in frames if start_ms <= frame["time_ms"] <= end_ms]
    if not window or window[0]["time_ms"] != start_ms or window[-1]["time_ms"] != end_ms:
        return bad("cycle_bounds_not_observed", len(window))
    times = [frame["time_ms"] for frame in window]
    gaps = [b-a for a, b in zip(times, times[1:])]
    if any(gap <= 0 for gap in gaps):
        return bad("invalid_observation_times", len(window))
    if len({(frame["width"], frame["height"]) for frame in window}) != 1:
        return bad("geometry_changed", len(window))
    if len(window) < 6:
        return bad("fewer_than_six_model_measurements", len(window))
    gap = max(gaps, default=0)
    if gap > maximum_gap_ms:
        return bad("model_measurement_gap", len(window))
    measurements = [measure_frame(frame, minimum_confidence) for frame in window]
    if any(not row["valid"] for row in measurements):
        return bad("unreliable_cycle_measurements", len(window))
    values = {
        "elbow_asymmetry_p90_deg": float(np.percentile([
            abs(row["left_elbow_deg"]-row["right_elbow_deg"]) for row in measurements
        ], 90, method="linear")),
        "shoulder_asymmetry_p90_deg": float(np.percentile([
            abs(row["left_shoulder_deg"]-row["right_shoulder_deg"]) for row in measurements
        ], 90, method="linear")),
    }
    return {"eligible": True, "reasons": [], "values": values, "samples": len(window),
            "maximum_gap_ms": gap,
            "minimum_joint_confidence": min(row["minimum_confidence"] for row in measurements)}
