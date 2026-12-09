"""Offline compatibility probe only; never supplies live coaching or verified labels.

Legacy angle channels retain their saved left/right identity. Both are included
even if one is poorly observed, so a failure of that old representation is visible.
No active-side inference, range normalization, or synthetic opposite arm is used.
"""
import numpy as np

PHONE_FEATURES = ('left_elbow', 'right_elbow', 'left_shoulder', 'right_shoulder')


def causal_average(values, width=5):
    values = np.asarray(values, dtype=np.float64)
    if values.ndim != 2 or values.shape[1] != 4 or not len(values) or not np.isfinite(values).all():
        raise ValueError('Expected finite nonempty [frames,4] angle values.')
    if isinstance(width, bool) or not isinstance(width, int) or width < 1:
        raise ValueError('Smoothing width must be a positive integer.')
    return np.stack([values[max(0, i-width+1):i+1].mean(axis=0) for i in range(len(values))])


def phone_sequences(record, positions=32):
    """Approximate the old *feature representation*, not old camera/rep inference.

    Five-frame means use the available full session before slicing rep windows.
    Unknown original pre-capture history, camera inference and old segmentation
    cannot be reproduced. Unresolved returns are excluded explicitly.
    """
    if record['schema_version'] != 'curl-coach-v1' or record['active_arm'] not in ('left', 'right'):
        raise ValueError('Expected a coach record with explicit working arm.')
    if positions < 2:
        raise ValueError('At least two interpolation positions required.')
    observations = [f['observation'] for f in record['frames']]
    times = np.asarray([o['timestamp_ms'] for o in observations], dtype=np.float64)
    if len(times) < 2 or not np.isfinite(times).all() or np.any(np.diff(times) <= 0):
        raise ValueError('Phone timestamps must be finite and strictly increasing.')
    def values(key):
        result = np.asarray([[o[key][f] for f in PHONE_FEATURES] for o in observations], dtype=np.float64)
        if not np.isfinite(result).all() or np.any((result < 0) | (result > 180)):
            raise ValueError('Missing/nonfinite/out-of-range phone angles; do not impute them.')
        return result
    normalized = causal_average(values('normalized_angles'))
    pixels = causal_average(values('pixel_scaled_angles'))
    selected_ids = [11, 13, 15, 23] if record['active_arm'] == 'left' else [12, 14, 16, 24]
    other_ids = [12, 14, 16, 24] if record['active_arm'] == 'left' else [11, 13, 15, 23]
    active_elbow = 0 if record['active_arm'] == 'left' else 1
    active_shoulder = active_elbow + 2
    sequences, rows, excluded = [], [], []
    for rep in record['reps']:
        ret = rep['returned']; cid = ret['cycle_id']
        if rep['session_id'] != record['session_id'] or rep['active_arm'] != record['active_arm']:
            raise ValueError('Rep provenance differs from capture session.')
        if ret['status'] != 'RESOLVED':
            excluded.append({'cycle_id': cid, 'reason': 'unresolved_return'})
            continue
        start, end = ret['observed_cycle']['start_ms'], ret['return_timestamp_ms']
        if end is None or end <= start or ret['observed_cycle']['status'] != 'COMPLETED':
            raise ValueError('Invalid resolved cycle boundaries.')
        selected = np.flatnonzero((times >= start) & (times <= end))
        if len(selected) < 2 or times[selected[0]] != start or times[selected[-1]] != end:
            raise ValueError('Cycle boundaries not covered by original observations.')
        ts = times[selected] - start
        query = np.linspace(0, end-start, positions)
        sequence = np.stack([np.interp(query, ts, normalized[selected, i]) for i in range(4)], axis=1)
        sequences.append(sequence.astype(np.float32))
        def strong_fraction(ids, minimum):
            valid = 0
            for index in selected:
                points = {v['index']: v for v in observations[index]['landmarks']}
                valid += all(j in points and all(points[j].get(f) is not None and
                    np.isfinite(points[j][f]) and minimum <= points[j][f] <= 1
                    for f in ('visibility', 'presence')) for j in ids)
            return valid / len(selected)
        rows.append({'cycle_id': cid, 'sample_count': len(selected),
                     'selected_joint_strong_fraction': strong_fraction(selected_ids, .8),
                     'opposite_joint_basic_fraction': strong_fraction(other_ids, .5),
                     'normalized_vs_pixel_5frame_mean_abs_difference_degrees': {
                         'selected_elbow': float(np.abs(normalized[selected, active_elbow]-pixels[selected, active_elbow]).mean()),
                         'selected_shoulder': float(np.abs(normalized[selected, active_shoulder]-pixels[selected, active_shoulder]).mean())},
                     'label_status': 'owner_intended_condition_not_verified_per_rep'})
    return (np.stack(sequences) if sequences else np.empty((0, positions, 4), dtype=np.float32)), rows, excluded


def require_mobile_ready(contract, active_arm_reviews):
    """A research result must not implicitly approve the frozen mobile contract."""
    if contract.get('training_ready') is not True or contract.get('live_camera_compatibility_verified') is not True:
        raise ValueError('Mobile training contract remains unapproved; research output cannot authorize deployment.')
    if not active_arm_reviews or any(r.get('active_arm') not in ('left', 'right') or
            r.get('status') != 'reviewed' or not r.get('evidence') for r in active_arm_reviews):
        raise ValueError('Working-arm evidence is unresolved.')
