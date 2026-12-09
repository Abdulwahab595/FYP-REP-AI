"""Research-only saved-channel ablations and selected-arm feature extraction."""
import numpy as np


def channel_training_views(sequences, labels, variant):
    """Labels remain weak session labels; no view is asserted to be the active arm."""
    X = np.asarray(sequences)
    y = np.asarray(labels)
    if X.ndim != 3 or X.shape[2] != 4 or len(X) != len(y) or not len(X) or not np.isfinite(X).all():
        raise ValueError('Expected nonempty aligned finite legacy sequences and labels.')
    left, right = X[:, :, [0, 2]], X[:, :, [1, 3]]
    if variant == 'saved_left':
        return left, y.copy(), np.ones(len(y))
    if variant == 'saved_right':
        return right, y.copy(), np.ones(len(y))
    if variant == 'pooled_saved_views':
        # Two recorded views of the same rep, NOT twice as many independent reps.
        return np.concatenate([left, right]), np.concatenate([y, y]), np.full(2*len(y), .5)
    raise ValueError('Unknown predeclared ablation variant.')


def selected_sequences(observations, windows, side, positions=32):
    """Read only the selected arm. Other-arm values may be absent or unusable.

    Raw selected normalized angles receive a causal five-frame mean before slicing.
    Returned features are research inputs even when quality eligibility is false.
    Windows must carry actual boundaries; this routine does not count or label reps.
    """
    if side not in ('left','right') or positions < 2:
        raise ValueError('Explicit selected side and at least two positions required.')
    times = np.asarray([o['timestamp_ms'] for o in observations], dtype=np.float64)
    if len(times) < 2 or not np.isfinite(times).all() or np.any(np.diff(times) <= 0):
        raise ValueError('Timestamps must be finite and strictly increasing.')
    fields = [side+'_elbow', side+'_shoulder']
    values = np.asarray([[o['normalized_angles'][key] for key in fields] for o in observations], dtype=np.float64)
    if not np.isfinite(values).all() or np.any((values < 0) | (values > 180)):
        raise ValueError('Do not impute missing or invalid selected-arm angles.')
    smoothed = np.stack([values[max(0,i-4):i+1].mean(axis=0) for i in range(len(values))])
    ids = [11,13,15,23] if side == 'left' else [12,14,16,24]
    def reliable(o, threshold):
        points = {v['index']:v for v in o['landmarks']}
        return all(j in points and all(points[j].get(f) is not None and np.isfinite(points[j][f]) and
            threshold <= points[j][f] <= 1 for f in ('visibility','presence')) for j in ids)
    def in_frame(o):
        points = {v['index']:v for v in o['landmarks']}
        return all(j in points and all(points[j].get(f) is not None and np.isfinite(points[j][f]) and
            0 <= points[j][f] <= 1 for f in ('x','y')) for j in ids)
    output, rows, excluded = [], [], []
    for window in windows:
        if window['status'] != 'RESOLVED':
            excluded.append({'cycle_id':window['cycle_id'], 'reason':'unresolved_return'})
            continue
        start, end = window['start_ms'], window['end_ms']
        if start is None or end is None or end <= start:
            raise ValueError('Resolved window has invalid bounds.')
        ix = np.flatnonzero((times >= start) & (times <= end))
        if len(ix) < 2 or times[ix[0]] != start or times[ix[-1]] != end:
            raise ValueError('Window boundaries must match actual observations.')
        query = np.linspace(0, end-start, positions)
        output.append(np.stack([np.interp(query,times[ix]-start,smoothed[ix,c]) for c in range(2)],axis=1).astype(np.float32))
        # Include smoothing history: pre-window bad measurements must not be hidden.
        history_ix = range(max(0, int(ix[0])-4), int(ix[-1])+1)
        strong = all(reliable(observations[i], .8) for i in history_ix)
        basic = all(reliable(observations[i], .5) for i in history_ix)
        geometry = all(in_frame(observations[i]) for i in history_ix)
        time_gap = float(np.diff(times[list(history_ix)]).max())
        view_caution = bool(window.get('view_caution',False))
        rows.append({'cycle_id':window['cycle_id'],'side':side,'start_ms':start,'end_ms':end,
                     'samples':len(ix),'strong_selected_joints_including_history':strong,
                     'basic_selected_joints_including_history':basic,'maximum_gap_ms':time_gap,
                     'selected_joints_in_frame_including_history':geometry,
                     'recorded_view_caution':view_caution,
                     'two_angle_quality_screen_passes':strong and basic and geometry and time_gap <= 500 and not view_caution,
                     'screen_is_not_deployment_approval':True})
    return (np.stack(output) if output else np.empty((0,positions,2),dtype=np.float32)), rows, excluded


def phone_case(record):
    if record['schema_version'] != 'curl-coach-v1':
        raise ValueError('Unsupported phone schema.')
    windows = []
    for rep in record['reps']:
        if rep['session_id'] != record['session_id'] or rep['active_arm'] != record['active_arm']:
            raise ValueError('Rep belongs to another session or arm.')
        returned = rep['returned']
        windows.append({'cycle_id':returned['cycle_id'],'status':returned['status'],
            'start_ms':returned['observed_cycle']['start_ms'],'end_ms':returned['return_timestamp_ms']})
    return [f['observation'] for f in record['frames']], windows, record['active_arm']
