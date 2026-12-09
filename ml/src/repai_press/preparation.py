"""Geometry and assisted cycle annotations, independent of learned form scores.

These offline boundaries are training annotations, not the mobile rep counter.
Coordinates are restored to pixel aspect ratio before measuring image angles.
"""
from __future__ import annotations

import math
import numpy as np
from scipy.signal import medfilt

FEATURE_NAMES = (
    "avg_elbow_p90_deg", "worst_arm_elbow_p90_deg",
    "left_elbow_p90_deg", "right_elbow_p90_deg",
    "avg_elbow_rom_p90_p10_deg", "avg_shoulder_p90_deg",
    "wrist_height_p90_torso_units", "elbow_asymmetry_p90_deg",
)


def joint_angle(a, b, c):
    u, v = a-b, c-b
    denominator = float(np.linalg.norm(u)*np.linalg.norm(v))
    if denominator <= 1e-8:
        raise ValueError("degenerate_joint_geometry")
    return math.degrees(math.acos(float(np.clip(np.dot(u,v)/denominator,-1,1))))


def measure_frame(frame, minimum_confidence=.6):
    result = {"time_ms": int(frame["time_ms"]), "valid": False, "reasons": []}
    width, height = frame.get("width",0), frame.get("height",0)
    if not math.isfinite(width) or not math.isfinite(height) or min(width,height)<=0:
        result["reasons"] = ["invalid_image_geometry"]
        return result
    lm = frame.get("landmarks",[])
    ids = (11,12,13,14,15,16,23,24)
    if len(lm)!=33 or any(len(lm[i])<5 for i in ids):
        result["reasons"] = ["missing_landmarks"]
        return result
    if any(not all(math.isfinite(x) for x in lm[i]) or
           not all(0<=lm[i][j]<=1 for j in (0,1,3,4)) for i in ids):
        result["reasons"] = ["invalid_or_out_of_frame_landmarks"]
        return result
    confidence = min(min(lm[i][3],lm[i][4]) for i in ids)
    result["minimum_confidence"] = confidence
    if confidence < minimum_confidence:
        result["reasons"] = ["low_joint_confidence"]
        return result
    points = np.asarray([p[:2] for p in lm],dtype=float)*np.array([width,height])
    try:
        left = joint_angle(points[11],points[13],points[15])
        right = joint_angle(points[12],points[14],points[16])
        left_shoulder = joint_angle(points[23],points[11],points[13])
        right_shoulder = joint_angle(points[24],points[12],points[14])
        torso = (np.linalg.norm(points[11]-points[23])+np.linalg.norm(points[12]-points[24]))/2
        if torso<=1e-8:
            raise ValueError("degenerate_torso_geometry")
    except ValueError as error:
        result["reasons"] = [str(error)]
        return result
    wrist_height = ((points[11,1]-points[15,1])+(points[12,1]-points[16,1]))/(2*torso)
    forearms_up = points[15,1]<points[13,1] and points[16,1]<points[14,1]
    result.update(valid=True,left_elbow_deg=left,right_elbow_deg=right,avg_elbow_deg=(left+right)/2,
                  left_shoulder_deg=left_shoulder,right_shoulder_deg=right_shoulder,
                  wrist_height_torso_units=float(wrist_height),
                  press_position=bool(forearms_up and min(left_shoulder,right_shoulder)>=40),
                  shoulder_span_torso_units=float(np.linalg.norm(points[11]-points[12])/torso))
    return result


def annotate_cycles(frames, candidate_peaks, config):
    """Find observed lower positions around visually audited peak candidates.

    Peak candidates and observed valleys never use the intended correct/error
    label. No count is forced to the owner's intended eight repetitions.
    """
    measurements = [measure_frame(f,config["minimum_joint_confidence"]) for f in frames]
    times = np.array([m["time_ms"] for m in measurements])
    if np.any(np.diff(times)<=0):
        raise ValueError("non_increasing_observation_times")
    values = np.array([m.get("avg_elbow_deg",np.nan) for m in measurements])
    good = np.isfinite(values)
    if not good.all():
        # No silent interpolation across missing measurements during annotation.
        raise ValueError("invalid_frames_require_explicit_review")
    smooth = medfilt(values,3)
    positions = np.array([m["press_position"] for m in measurements])
    peak_indices = [int(p["index"]) for p in candidate_peaks]
    if any(a>=b for a,b in zip(peak_indices,peak_indices[1:])):
        raise ValueError("invalid_peak_order")
    valleys = []
    edges = [0]+peak_indices+[len(frames)-1]
    for i in range(len(peak_indices)+1):
        lo, hi = edges[i],edges[i+1]
        options = [j for j in range(lo,hi+1) if positions[j]]
        if not options:
            valleys.append(None)
            continue
        lowest = min(smooth[j] for j in options)
        near = [j for j in options if smooth[j]<=lowest+.5]
        valleys.append(near[len(near)//2])
    cycles = []
    for number, peak in enumerate(peak_indices):
        start, end = valleys[number],valleys[number+1]
        reasons = []
        if start is None or end is None or not start<peak<end:
            reasons.append("unobserved_lower_position")
        else:
            duration = int(times[end]-times[start])
            if not config["minimum_cycle_ms"]<=duration<=config["maximum_cycle_ms"]:
                reasons.append("cycle_duration_outside_review_range")
            if min(times[peak]-times[start],times[end]-times[peak])<config["minimum_half_cycle_ms"]:
                reasons.append("unobserved_movement_half")
            if min(smooth[peak]-smooth[start],smooth[peak]-smooth[end])<config["minimum_peak_excursion_deg"]:
                reasons.append("insufficient_observed_up_down_travel")
        cycles.append({"index":number+1,"start_index":start,"peak_index":peak,"end_index":end,
                       "start_ms":int(times[start]) if start is not None else None,
                       "peak_ms":int(times[peak]),"end_ms":int(times[end]) if end is not None else None,
                       "status":"COMPLETED" if not reasons else "REVIEW_REQUIRED","reasons":reasons})
    return measurements,cycles


def cycle_features(measurements, cycle, maximum_gap_ms=350):
    if cycle["status"]!="COMPLETED":
        return {"eligible":False,"reasons":list(cycle["reasons"]),"values":None}
    rows = measurements[cycle["start_index"]:cycle["end_index"]+1]
    reasons = []
    if len(rows)<6 or not all(r["valid"] for r in rows):
        reasons.append("insufficient_reliable_cycle_measurements")
    if rows and max(np.diff([r["time_ms"] for r in rows]),default=0)>maximum_gap_ms:
        reasons.append("tracking_gap")
    if reasons:
        return {"eligible":False,"reasons":reasons,"values":None}
    left = np.array([r["left_elbow_deg"] for r in rows])
    right = np.array([r["right_elbow_deg"] for r in rows])
    avg = (left+right)/2
    p = lambda a,q: float(np.percentile(a,q,method="linear"))
    values = {
        "avg_elbow_p90_deg":p(avg,90),
        "worst_arm_elbow_p90_deg":p(np.minimum(left,right),90),
        "left_elbow_p90_deg":p(left,90),"right_elbow_p90_deg":p(right,90),
        "avg_elbow_rom_p90_p10_deg":p(avg,90)-p(avg,10),
        "avg_shoulder_p90_deg":p([(r["left_shoulder_deg"]+r["right_shoulder_deg"])/2 for r in rows],90),
        "wrist_height_p90_torso_units":p([r["wrist_height_torso_units"] for r in rows],90),
        "elbow_asymmetry_p90_deg":p(np.abs(left-right),90),
    }
    assert tuple(values)==FEATURE_NAMES
    assert all(math.isfinite(x) for x in values.values())
    return {"eligible":True,"reasons":[],"values":values,"samples":len(rows),
            "minimum_joint_confidence":min(r["minimum_confidence"] for r in rows)}
