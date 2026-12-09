"""Complete-rep features shared by training and future Kotlin inference.

Input angles have already been smoothed by the collector. No further smoothing
or per-rep range normalization is performed here.
"""
import numpy as np

FEATURES = ("elbow_angle", "right_elbow_angle", "left_shoulder_angle", "right_shoulder_angle")
LABELS = ("correct", "elbow_moving", "partial_range")
CONTRACT = {
    "version": "legacy-curl-angles-v1-provisional",
    "purpose": "four-channel forensic audit, not an approved bilateral training contract",
    "training_ready": False,
    "training_blocker": "Owner confirmed single-arm curls; actual active arm per recording is not yet established.",
    "live_camera_compatibility_verified": False,
    "features": list(FEATURES),
    "labels": list(LABELS),
    "positions": 32,
    "dtype": "float32",
    "input_shape": [1, 32, 4],
    "interpolation": "linear at 32 equally spaced elapsed-time positions including both endpoints",
    "source_smoothing": "already smoothed by collector; do not smooth again",
    "normalization": "per-channel training mean/std across repetitions and positions; minimum std 1 degree",
    "prediction_timing": "completed repetition only",
    "geometry": "legacy normalized x/y geometry; rotation and aspect compatibility unresolved",
}


def active_arm_sequence(frames, active_arm):
    """Canonical active elbow/shoulder pair only when the side is established.

    Never synthesize an opposite arm or infer a side from largest observed ROM.
    """
    if active_arm not in ("left", "right"):
        raise ValueError("Active arm must be explicitly established as left or right.")
    selected = (FEATURES[0], FEATURES[2]) if active_arm == "left" else (FEATURES[1], FEATURES[3])
    return resample_rep(frames, features=selected)


def frame_arrays(frames, features=FEATURES):
    if len(frames) < 2:
        raise ValueError("At least two observed samples are required.")
    timestamps = np.asarray([f["timestamp"] for f in frames], dtype=np.float64)
    angles = np.asarray([[f["features"][key] for key in features] for f in frames], dtype=np.float64)
    if not np.isfinite(timestamps).all() or not np.isfinite(angles).all():
        raise ValueError("Non-finite timestamps or angles.")
    if np.any(np.diff(timestamps) <= 0):
        raise ValueError("Sample timestamps must strictly increase.")
    if np.any((angles < 0) | (angles > 180)):
        raise ValueError("Angle outside the collector's 0–180 degree domain.")
    return timestamps, angles


def resample_rep(frames, positions=32, features=FEATURES):
    if positions < 2:
        raise ValueError("At least two interpolation positions are required.")
    timestamps, angles = frame_arrays(frames, features)
    elapsed = timestamps - timestamps[0]
    query = np.linspace(0.0, elapsed[-1], positions)
    return np.stack([np.interp(query, elapsed, angles[:, i]) for i in range(len(features))], axis=1).astype(np.float32)


def fit_normalizer(training_sequences):
    values = np.asarray(training_sequences, dtype=np.float64)
    if values.ndim != 3 or values.shape[-1] not in (2, 4) or len(values) == 0:
        raise ValueError("Expected nonempty [repetitions, positions, two or four channels].")
    if not np.isfinite(values).all():
        raise ValueError("Training sequences contain non-finite values.")
    return {
        "mean": values.mean(axis=(0, 1)).tolist(),
        "std": np.maximum(values.std(axis=(0, 1)), 1.0).tolist(),
        "scope": "training partition only; one mean/std per channel",
    }


def normalize(sequences, normalizer):
    values = np.asarray(sequences, dtype=np.float64)
    mean = np.asarray(normalizer["mean"], dtype=np.float64)
    std = np.asarray(normalizer["std"], dtype=np.float64)
    if mean.ndim != 1 or len(mean) not in (2, 4) or std.shape != mean.shape or not np.isfinite(mean).all() or not np.isfinite(std).all() or np.any(std <= 0):
        raise ValueError("Invalid normalizer constants.")
    if values.ndim < 1 or values.shape[-1] != len(mean) or not np.isfinite(values).all():
        raise ValueError("Invalid feature tensor.")
    return ((values - mean) / std).astype(np.float32)
