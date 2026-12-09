"""Issue-specific research features. No fitted parameters or app decisions here."""
import numpy as np

ISSUES = ('incomplete_extension', 'upper_arm_movement')


def summary_feature(values, issue):
    """A return-only extension statistic or offset-invariant shoulder motion."""
    if issue not in ISSUES:
        raise ValueError('Unknown issue.')
    a = np.asarray(values, dtype=np.float64)
    if a.ndim != 1 or len(a) < 4 or not np.isfinite(a).all() or np.any((a < 0) | (a > 180)):
        raise ValueError('Expected finite one-channel angle sequence in [0,180].')
    if issue == 'upper_arm_movement':
        return float(np.percentile(a,90)-np.percentile(a,10))
    returned = a[int(a.argmin())+1:]
    # An endpoint alone cannot stand in for an observed return.
    if len(returned) < 3:
        return None
    return float(np.percentile(returned,90))


def observed_issue_feature(observations, window, side, issue, positions=32):
    """Extract one selected-arm issue independently; retain quality exclusions.

    Failed quality still permits a forced diagnostic feature, when angles exist.
    Missing issue angles or unresolved windows produce no feature, not imputation.
    This screen is not an app deployment contract or a camera-view detector.
    """
    if side not in ('left','right') or issue not in ISSUES or positions < 4:
        raise ValueError('Explicit arm, known issue and >=4 positions required.')
    result = {'cycle_id':window['cycle_id'],'issue':issue,'side':side,'feature':None,
              'quality_screen_passes':False,'reasons':[],'screen_is_not_deployment_approval':True}
    if window['status'] != 'RESOLVED':
        result['reasons'] = ['unresolved_return']
        return result
    t = np.asarray([o['timestamp_ms'] for o in observations], dtype=np.float64)
    if len(t)<2 or not np.isfinite(t).all() or np.any(np.diff(t)<=0):
        raise ValueError('Timestamps must be finite and strictly increasing.')
    start,end = window['start_ms'],window['end_ms']
    if start is None or end is None or not np.isfinite([start,end]).all() or end <= start:
        raise ValueError('Invalid resolved bounds.')
    ix = np.flatnonzero((t>=start)&(t<=end))
    if len(ix)<2 or t[ix[0]]!=start or t[ix[-1]]!=end:
        raise ValueError('Bounds must be actual observations.')
    first,last = int(ix[0]),int(ix[-1])
    history_start = max(0,first-4)
    field = side+('_elbow' if issue=='incomplete_extension' else '_shoulder')
    raw = np.asarray([o['normalized_angles'].get(field) for o in observations[history_start:last+1]], dtype=np.float64)
    if not np.isfinite(raw).all() or np.any((raw<0)|(raw>180)):
        result['reasons'] = ['invalid_required_angle_including_history']
        return result
    smoothed = np.asarray([raw[max(0,i-history_start-4):i-history_start+1].mean() for i in ix])
    a = np.interp(np.linspace(0,end-start,positions),t[ix]-start,smoothed).astype(np.float32)
    result['feature'] = summary_feature(a,issue)
    if result['feature'] is None: result['reasons'].append('too_few_return_positions')
    joints = [11,13,15] if issue=='incomplete_extension' else [11,13,23]
    if side=='right': joints = [j+1 for j in joints]
    confidence,geometry = True,True
    for o in observations[history_start:last+1]:
        points = {v['index']:v for v in o['landmarks']}
        confidence &= all(j in points and all(points[j].get(k) is not None and np.isfinite(points[j][k]) and
            .8 <= points[j][k] <= 1 for k in ('visibility','presence')) for j in joints)
        geometry &= all(j in points and all(points[j].get(k) is not None and np.isfinite(points[j][k]) and
            0 <= points[j][k] <= 1 for k in ('x','y')) for j in joints)
    maximum_gap = float(np.diff(t[history_start:last+1]).max())
    if not confidence: result['reasons'].append('required_joint_confidence')
    if not geometry: result['reasons'].append('required_joint_out_of_frame_or_missing')
    if maximum_gap > 500: result['reasons'].append('observation_gap')
    if window.get('view_caution',False): result['reasons'].append('recorded_view_caution')
    result.update(samples=len(ix),maximum_gap_ms=maximum_gap,
                  required_landmark_indices=joints,quality_screen_passes=not result['reasons'])
    return result
