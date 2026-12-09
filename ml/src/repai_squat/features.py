"""Auditable selected-leg geometry and quality gates; no learned parameters."""
from __future__ import annotations

import math
import numpy as np

SIDES = {"left": (23, 25, 27), "right": (24, 26, 28)}


def leg_measurement(frame, side):
    if side not in SIDES:
        raise ValueError("Explicit left or right leg required.")
    points = {int(p[0]): p for p in frame["landmarks"]}
    selected = [points.get(i) for i in SIDES[side]]
    if any(p is None or len(p) < 6 for p in selected):
        return {"knee_degrees": None, "confidence": 0.0, "issue": "missing_leg_landmarks"}
    if any(not all(math.isfinite(v) for v in (p[1], p[2], p[4], p[5])) or
           not 0 <= p[1] <= 1 or not 0 <= p[2] <= 1 or
           not 0 <= p[4] <= 1 or not 0 <= p[5] <= 1 for p in selected):
        return {"knee_degrees": None, "confidence": 0.0, "issue": "invalid_leg_landmarks"}
    width, height = frame["width"], frame["height"]
    if width <= 0 or height <= 0:
        return {"knee_degrees": None, "confidence": 0.0, "issue": "invalid_geometry"}
    hip, knee, ankle = selected
    a = np.array([(hip[1]-knee[1])*width, (hip[2]-knee[2])*height])
    b = np.array([(ankle[1]-knee[1])*width, (ankle[2]-knee[2])*height])
    length = float(np.linalg.norm(a)*np.linalg.norm(b))
    confidence = min(min(p[4], p[5]) for p in selected)
    if length <= 1e-9:
        return {"knee_degrees": None, "confidence": confidence, "issue": "degenerate_leg_geometry"}
    angle = math.degrees(math.acos(float(np.clip(np.dot(a, b)/length, -1, 1))))
    return {"knee_degrees": angle, "confidence": confidence,
            "issue": "leg_not_reliable_for_counting" if confidence < .5 else None}


def choose_leg(frames):
    """One side for the entire clip; never substitute a hidden/opposite leg."""
    if not frames:
        raise ValueError("No observations.")
    sides = {}
    for side in SIDES:
        values = [leg_measurement(f, side) for f in frames]
        sides[side] = (sum(v["issue"] is None and v["confidence"] >= .8 for v in values),
                       float(np.median([v["confidence"] for v in values])))
    selected = max(SIDES, key=lambda side: sides[side])
    return selected, sides


def depth_feature(frames, event, side, quality):
    """P10 of unsmoothed pixel knee angles in an observed complete cycle.

    The counting trace may use lower-confidence samples; classification preserves
    uncertainty. Scores never use backgrounds, side identity or absolute x/y.
    """
    result = {"feature": None, "eligible": False, "reasons": []}
    if event["status"] != "COMPLETED":
        result["reasons"] = ["cycle_not_completed"]
        return result
    start, end = event["start_ms"], event["end_ms"]
    window = [f for f in frames if start <= f["time_ms"] <= end]
    if len(window) < 2 or window[0]["time_ms"] != start or window[-1]["time_ms"] != end:
        result["reasons"] = ["cycle_bounds_not_observed"]
        return result
    times = np.array([f["time_ms"] for f in window])
    if np.any(np.diff(times) <= 0):
        result["reasons"] = ["invalid_observation_times"]
        return result
    measurements = [leg_measurement(f, side) for f in window]
    if len({(f["width"], f["height"]) for f in window}) != 1:
        result["reasons"] = ["geometry_changed"]
        return result
    reliable = np.array([m["issue"] is None and m["confidence"] >= quality["minimum_joint_confidence"]
                         for m in measurements])
    count = int(reliable.sum())
    result.update(samples=len(window), reliable_samples=count, reliable_fraction=count/len(window))
    if count < quality["minimum_reliable_samples"]:
        result["reasons"].append("too_few_reliable_samples")
    if count/len(window) < quality["minimum_reliable_fraction"]:
        result["reasons"].append("low_reliable_fraction")
    good_times = times[reliable]
    # Include both interval edges; quality cannot silently erase an endpoint gap.
    maximum_gap = float(np.diff(np.r_[start, good_times, end]).max()) if count else float(end-start)
    result["maximum_reliable_gap_ms"] = maximum_gap
    if maximum_gap > quality["maximum_reliable_gap_ms"]:
        result["reasons"].append("reliable_tracking_gap")
    bottom = event["bottom_ms"]
    bottom_reliable = int((reliable & (np.abs(times-bottom) <= quality["bottom_neighbourhood_ms"])).sum())
    result["reliable_bottom_samples"] = bottom_reliable
    if bottom_reliable < quality["minimum_reliable_bottom_samples"]:
        result["reasons"].append("bottom_not_reliably_observed")
    if not result["reasons"]:
        values = [m["knee_degrees"] for m, good in zip(measurements, reliable) if good]
        result["feature"] = float(np.percentile(values, 10, method="linear"))
        result["eligible"] = True
    return result


def score_parameters(artifact, value):
    if not math.isfinite(value):
        raise ValueError("Finite knee statistic required.")
    return (value-artifact["mean"])/artifact["scale"]*artifact["coefficient"]+artifact["intercept"]


def sigmoid(value):
    return 1/(1+math.exp(-value)) if value >= 0 else math.exp(value)/(1+math.exp(value))
