"""Observed-cycle features and uncertainty for the reference-free learned depth experiment."""
from __future__ import annotations

from collections import Counter
import math
import numpy as np

from .features import SIDES, depth_feature, leg_measurement


def bottom_features(frames, event, side, quality):
    """Preserve whole-cycle quality and require reliable, gap-bounded actual bottom samples."""
    if side not in SIDES:
        raise ValueError("Explicit selected leg required")
    base=depth_feature(frames,event,side,quality)
    def bad(reason):
        return {"eligible":False,"features":None,"reasons":[reason],"bottom_times_ms":[]}
    if not base["eligible"]:
        return {"eligible":False,"features":None,"reasons":base["reasons"],"bottom_times_ms":[]}
    window=[frame for frame in frames if event["start_ms"]<=frame["time_ms"]<=event["end_ms"]]
    ids=SIDES[side]
    for frame in window:
        counts=Counter(int(p[0]) for p in frame["landmarks"])
        if any(counts[joint]!=1 for joint in ids):
            return bad("missing_or_duplicate_selected_joints")
    knees=[];thighs=[];times=[]
    for frame in window:
        if abs(frame["time_ms"]-event["bottom_ms"])>quality["bottom_neighbourhood_ms"]:
            continue
        leg=leg_measurement(frame,side)
        if leg["issue"] is not None or leg["confidence"]<quality["minimum_joint_confidence"]:
            continue
        points={int(p[0]):p for p in frame["landmarks"]}
        hip,knee=points[ids[0]],points[ids[1]]
        dx=(knee[1]-hip[1])*frame["width"];dy=(knee[2]-hip[2])*frame["height"]
        length=math.hypot(dx,dy)
        if length<=1e-9:
            continue
        knees.append(leg["knee_degrees"]);thighs.append(dy/length);times.append(frame["time_ms"])
    if len(times)<quality["minimum_reliable_bottom_samples"]:
        return bad("bottom_not_reliably_observed")
    if any(b<=a or b-a>quality["maximum_bottom_support_gap_ms"] for a,b in zip(times,times[1:])):
        return bad("bottom_tracking_gap")
    return {"eligible":True,"features":{"bottom_knee_median_deg":float(np.median(knees)),
        "bottom_thigh_vertical_fraction":float(np.median(thighs))},"reasons":[],"bottom_times_ms":times}


def margin_state(score,lower=.2,upper=.8):
    if not math.isfinite(score) or not 0<=score<=1 or not 0<lower<.5<upper<1:
        raise ValueError("Finite score and a valid uncertainty band required")
    return "REFERENCE_DEPTH" if score<=lower else "SHALLOW" if score>=upper else "UNKNOWN"


def portable_score(features,model):
    names=model["feature_names"]
    if any(name not in features or not math.isfinite(features[name]) for name in names):
        raise ValueError("Finite features required")
    z=model["intercept"]+sum(coef*(features[name]-mean)/scale for name,mean,scale,coef in
        zip(names,model["means"],model["scales"],model["coefficients"]))
    return 1/(1+math.exp(-z)) if z>=0 else math.exp(z)/(1+math.exp(z))
