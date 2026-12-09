"""Run from ml: python tools/probe_legacy_transfer.py. Writes only research outputs."""
from pathlib import Path
from collections import Counter
import hashlib, json, sys, warnings
import numpy as np
import sklearn
from sklearn.linear_model import LogisticRegression
from sklearn.preprocessing import StandardScaler
from sklearn.metrics import accuracy_score, confusion_matrix, f1_score
from sklearn.exceptions import ConvergenceWarning

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT/'src'))
from repai_curl.dataset import build_manifest, write_json
from repai_curl.preprocessing import resample_rep, FEATURES
from repai_curl.legacy_transfer import phone_sequences, require_mobile_ready


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main():
    prepared = ROOT/'data/prepared/v1'
    config_path = ROOT/'config/legacy_transfer_probe_v1.json'
    cfg = json.loads(config_path.read_text())
    out = ROOT/'data/development/legacy-transfer-v1'
    out.mkdir(parents=True, exist_ok=True)
    frozen_paths = sorted(p for p in prepared.iterdir() if p.is_file())
    frozen_hashes = {str(p): sha(p) for p in frozen_paths}
    manifest = json.loads((prepared/'manifest.json').read_text())
    current = build_manifest(ROOT/'data/raw')
    if current != manifest:
        raise ValueError('Original data or frozen preparation contract changed.')
    assert cfg['features'] == list(FEATURES) and cfg['deployable'] is False
    refs = [r for r in manifest['reps'] if r['candidate']]
    sequences = []
    for row in refs:
        source = json.loads((ROOT/'data/raw'/row['file']).read_text(encoding='utf-8-sig'))
        rep = next(r for r in source['reps'] if r['rep_id'] == row['rep_id'])
        sequences.append(resample_rep(rep['frames'], positions=cfg['positions']))
    X = np.stack(sequences)
    with np.load(prepared/'sequences.npz', allow_pickle=False) as saved:
        assert np.array_equal(X, saved['X'])
        assert [r['rep_key'] for r in refs] == saved['rep_key'].tolist()
    X = X.reshape(len(X), -1)
    y = np.asarray([r['label'] for r in refs])
    train = np.asarray([r['split'] == cfg['fit_partition'] for r in refs])
    evaluation = np.asarray([r['split'] == cfg['evaluation_partition'] for r in refs])
    assert not np.any(train & evaluation) and np.all(train | evaluation)
    train_sessions = {r['session_sha256'] for r, include in zip(refs, train) if include}
    evaluation_sessions = {r['session_sha256'] for r, include in zip(refs, evaluation) if include}
    assert train_sessions.isdisjoint(evaluation_sessions)
    scaler = StandardScaler().fit(X[train])
    model = LogisticRegression(C=cfg['C'], class_weight=cfg['class_weight'], max_iter=cfg['max_iter'], random_state=cfg['random_state'])
    with warnings.catch_warnings():
        warnings.simplefilter('error', ConvergenceWarning)
        model.fit(scaler.transform(X[train]), y[train])
    classes = model.classes_.tolist()
    predicted = model.predict(scaler.transform(X[evaluation]))
    artifact = out/'experimental_stored_label_model.npz'
    np.savez_compressed(artifact, classes=model.classes_, coefficient=model.coef_, intercept=model.intercept_, mean=scaler.mean_, scale=scaler.scale_)
    # Numeric export parity for every old sample; never label this Android parity.
    with np.load(artifact, allow_pickle=False) as saved:
        logits = ((X-saved['mean'])/saved['scale']) @ saved['coefficient'].T + saved['intercept']
        assert np.array_equal(saved['classes'][logits.argmax(axis=1)], model.predict(scaler.transform(X)))
    phone_results = []
    for case in cfg['phone_cases']:
        path = ROOT/'data/development/phone-coach'/case['file']
        record = json.loads(path.read_text())
        values, rows, excluded = phone_sequences(record, cfg['positions'])
        if not len(values):
            raise ValueError('Selected phone case has no resolved cycles.')
        flattened = values.reshape(len(values), -1)
        predicted_phone = model.predict(scaler.transform(flattened))
        with np.load(artifact, allow_pickle=False) as saved:
            logits = ((flattened-saved['mean'])/saved['scale']) @ saved['coefficient'].T + saved['intercept']
            assert np.array_equal(saved['classes'][logits.argmax(axis=1)], predicted_phone)
        for row, pred in zip(rows, predicted_phone):
            row['predicted_legacy_label'] = str(pred)
        comparison = case['legacy_comparison_label']
        phone_results.append({**case, 'sha256': sha(path), 'cycles': len(rows),
            'predictions': dict(Counter(predicted_phone)), 'owner_intent_agreement_count': None if comparison is None else int(sum(predicted_phone == comparison)),
            'comparison_limitation': 'Owner intent is not per-rep verified truth; partial_range meaning is unresolved and not scored against incomplete_extension.',
            'per_rep': rows, 'excluded_cycles': excluded})
    reviews = json.loads((prepared/'active_arm_review.json').read_text())
    contract = json.loads((prepared/'feature_contract.json').read_text())
    try:
        require_mobile_ready(contract, reviews)
    except ValueError as exc:
        refusal = str(exc)
    else:
        raise AssertionError('Legacy contract unexpectedly admitted for mobile training.')
    report = {
        'experiment': cfg, 'config_sha256': sha(config_path), 'source_fingerprint': manifest['source_fingerprint'],
        'code_sha256': {str(path.relative_to(ROOT)): sha(path) for path in [Path(__file__), ROOT/'src/repai_curl/legacy_transfer.py', ROOT/'src/repai_curl/preprocessing.py']},
        'numpy': np.__version__, 'scikit_learn': sklearn.__version__, 'trained_this_checkpoint': True,
        'training': {'reps': int(train.sum()), 'sessions': len(train_sessions), 'labels': dict(Counter(y[train])), 'scaler_fit_scope': 'development only, per interpolated position/channel', 'input': 'both saved channels, not a verified active-arm representation'},
        'legacy_evaluation': {'reps': int(evaluation.sum()), 'sessions': len(evaluation_sessions), 'classes': classes,
            'stored_label_accuracy': float(accuracy_score(y[evaluation], predicted)), 'macro_f1': float(f1_score(y[evaluation], predicted, average='macro')),
            'confusion_matrix': confusion_matrix(y[evaluation], predicted, labels=classes).tolist(),
            'status': 'Previously explored same-person sessions; not final/generalized form accuracy'},
        'phone_transfer_stress_test': phone_results,
        'readiness': {'mobile_training_contract_approved': False, 'mobile_admitted_sessions': 0,
            'candidate_sessions': len(reviews), 'candidate_reps': len(refs),
            'verified_active_arm_sessions': sum(r['active_arm'] in ('left','right') and r['status']=='reviewed' and bool(r['evidence']) for r in reviews),
            'refusal': refusal, 'blockers': ['active_arm_provenance', 'per_rep_form_label_validity', 'partial_range_target_meaning', 'feature_and_segmentation_compatibility', 'one_participant_and_no_fresh_final_test']},
        'artifact': {'path': str(artifact), 'sha256': sha(artifact), 'offline_prediction_parity': 'passed', 'deployable': False, 'android_parity_tested': False},
        'limitations': ['No hyperparameter search or phone-example fitting in this checkpoint.', 'The old dataset and new phone trials are previously examined development evidence.', 'A confidence score or model label is not a verified form diagnosis.', 'Phone approximation retains recorded opposite-arm estimates despite occlusion so the representation weakness is visible; it is not eligible for live use.', 'Five-frame smoothing matches the old buffer rule but cannot recreate missing frame history, camera pose inference, old timestamps, legacy float/serialization rounding or old rep boundaries.'],
        'originals_and_frozen_preparation_unchanged': all(sha(Path(path)) == digest for path,digest in frozen_hashes.items()) and build_manifest(ROOT/'data/raw') == manifest,
        'apk_changed': False
    }
    assert report['originals_and_frozen_preparation_unchanged']
    write_json(out/'report.json', report)
    write_json(out/'fit_and_evaluation_manifest.json', {
        'config_sha256': sha(config_path), 'source_fingerprint': manifest['source_fingerprint'],
        'training_rep_keys': [r['rep_key'] for r,flag in zip(refs,train) if flag],
        'evaluation_rep_keys': [r['rep_key'] for r,flag in zip(refs,evaluation) if flag],
        'sessions': [{k:s[k] for k in ('file','sha256','label','split','active_arm','annotation_status')}
                     for s in manifest['sessions'] if s['candidate']],
        'mobile_eligible': False,
        'scope': 'Every row is eligible only for this provisional stored-label experiment; no physical-arm assignment or verified error label is added.'})
    write_json(out/'legacy_evaluation_predictions.json', [dict(rep_key=r['rep_key'], file=r['file'], stored_label=r['label'], prediction=str(pred)) for r,pred in zip([r for r,flag in zip(refs,evaluation) if flag],predicted)])
    print(json.dumps({'training': report['training'], 'legacy_evaluation': report['legacy_evaluation'], 'phone': [{k:r[k] for k in ('owner_intent','cycles','predictions','owner_intent_agreement_count')} for r in phone_results], 'mobile_ready': False, 'unchanged': report['originals_and_frozen_preparation_unchanged'], 'report': str(out/'report.json')}, indent=2))


if __name__ == '__main__':
    main()
