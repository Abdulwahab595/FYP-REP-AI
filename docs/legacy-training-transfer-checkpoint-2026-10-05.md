# Iteration 2 training and phone-transfer checkpoint — 5 October 2026

## Outcome

One small experimental model was fitted to the original JSON data and saved for reproducible offline use. It predicts the original stored session labels; it is not an approved live form classifier. The current v0.5 APK and coaching rules are unchanged.

The original data is demonstrably useful for learning its recorded class patterns. This alone does not establish improved coaching. In the phone transfer check, the baseline calls the owner's sixth normal curl `partial_range` and calls the second intended incomplete-extension curl `elbow_moving`. Those are meaningful limitations relative to the owner reports and current rule outputs. It must not be deployed merely because its old-data score is high.

## Correction to earlier status wording

The statement that no training had ever happened was too broad. Earlier feasibility work in workspace `work/rep-ai-feasibility/results.json` and `work/rep_ai_feasibility_probe.py` had already fitted logistic-regression, random-forest and decision-stump classifiers. These were exploratory stored-label experiments, not validated/exported mobile form models. Their saved out-of-fold and later-session results predate this checkpoint. The new checkpoint builds on the four-angle logistic baseline rather than pretending that learnability was untested.

The historical four-angle logistic probe matched 92.94% of stored labels in grouped cross-validation and 85.58% in its later-session split. These are historical, previously explored same-person results, not new or independent validation. They reinforce the need to avoid generalizing one favorable split.

## Fixed experiment and source integrity

- Original snapshot: 79 files, including 11 exact duplicates; 62 unique candidate curl sessions / 496 reps remain unchanged.
- Fit: 50 development sessions / 400 reps (152 `correct`, 128 `elbow_moving`, 120 `partial_range`).
- Separate legacy evaluation: the already-reserved 12 sessions / 96 reps (32 per label). Neither this partition nor the phone examples are a fresh final test; they were examined during prior development.
- Model: StandardScaler followed by LogisticRegression, C=1, balanced class weights, seed 17, maximum 2,500 iterations. One fixed configuration; no phone-example fitting or hyperparameter search.
- Input: the four saved elbow/shoulder channels, 32 elapsed-time interpolation positions, flattened to 128 values. Scaling is fitted on the 400 training reps only, per position/channel for this baseline. This is a separate research contract from the earlier provisional per-channel normalizer.
- Original channel identity is preserved. Neither channel is asserted to represent the physical working arm. No synthetic arm or new ground-truth labels are created.
- Every source hash and all frozen prepared artifacts are checked; original data, splits and review annotations are preserved. Reconstruction matches the prepared tensors exactly, and complete sessions are disjoint across fit/evaluation.

## Results and interpretation

Separate old-data evaluation: **94/96 stored labels matched**, macro-F1 0.97899. Two stored `correct` examples are classified as errors. This is agreement with old labels for the same participant, not 97.9% live coaching accuracy.

| Recent phone trial | Cycles | Experimental output | Meaning |
|---|---:|---|---|
| Owner's six normal curls, v0.5 | 6 | 5 `correct`, 1 `partial_range` | Sixth rep receives an unwanted error label relative to owner intent; current app gave no correction. |
| Five intended incomplete-extension curls, v0.4 | 5 | 4 `partial_range`, 1 `elbow_moving` | Legacy range meaning remains unresolved; do not score this as four correct detections. Second cycle disagrees with the intended error. |
| Five intended elbow-moving curls, v0.5 | 5 | 5 `elbow_moving` | Matches set intent, but all five use uncertain opposite-arm inputs; fifth also had uncertain selected elbow evidence in the rule audit. Not grounds to erase UNKNOWN. |

Phone transfer uses existing raw normalized angles, a causal five-frame mean before rep slicing, and the current resolved movement windows. This approximates the old input representation. It cannot recreate the old camera inference, omitted pre-capture history, legacy float/serialization rounding or old segmentation. It is explicitly a stress test, not feature-parity certification.

Every evaluated phone frame fails the all-required-joints basic quality check for the opposite arm. That is the key input limitation of this both-channel model in a side-view single-arm app. It still outputs a class because the research experiment intentionally measures the old representation's behavior. The deployed app must continue rejecting unsupported measurements. Selected-elbow normalized-versus-pixel differences average about 4.34–7.11 degrees across these rep windows even after applying the same five-frame smoothing to both. Do not insert pixel angles directly into the trained normalized-angle model.

## Eligibility decision

**Zero original sessions are currently admitted under a verified selected-arm mobile training contract.** All 62 remain usable for explicitly provisional research such as this experiment. These two statements are compatible: fitting a stored-label classifier does not validate its physical inputs or coach outputs.

Unresolved items are working-arm provenance, reliability of old per-rep form labels, live feature/segmentation compatibility, and the range-label meaning. The old curl specification says missing full flexion, while the source folder says incomplete extension; existing descriptive measurements suggest both reduced extension and reduced flexion. An owner clarification about the intended old error has been requested. Any answer documents intent only and does not automatically verify every old rep or working arm.

The original `training_ready: false` contract remains unchanged. The new research helper explicitly refuses to treat an unapproved/mobile-incompatible contract or unresolved arm review as deployment approval. There is no model asset in the APK from this experiment.

## Reproducible artifacts and validation

- Config: `ml/config/legacy_transfer_probe_v1.json`.
- Runner: from `ml`, run `python tools/probe_legacy_transfer.py` with the existing Python 3.10 environment (NumPy 2.1.3, scikit-learn 1.6.1).
- Feature adapter/guard: `ml/src/repai_curl/legacy_transfer.py`.
- Private research outputs: `ml/data/development/legacy-transfer-v1/report.json`, `fit_and_evaluation_manifest.json`, `legacy_evaluation_predictions.json`, and `experimental_stored_label_model.npz`.
- Coefficients, class order and scaler are saved as numeric arrays. Exported-array predictions match the Python estimator for all 496 old examples and all 16 evaluated phone cycles. This is numerical offline parity, not Android integration.
- **37 Python tests passed** (25 existing plus 12 new test cases), including causality, full-session smoothing history, side identity, missing/bad inputs, unresolved returns and refusal to approve mobile use. Raw test evidence: workspace `work/legacy-transfer-python-tests.xml`.

## Next bounded step

Resolve owner intent for the old `partial_range` recordings if known, without guessing. Then investigate a representation that relies on the visible working arm rather than uncertain opposite-arm values, using a clearly marked offline sensitivity/ablation experiment and the already-supplied three videos as development evidence. Unknown old active-arm assignments remain unknown; any arm-agnostic/weak-supervision alternative needs its own explicit contract and evaluation. Do not optimize this fixed baseline until it merely memorizes the three phone trials. Later deployment requires fresh validation, including unwanted-correction checks, with the existing rule-based coach retained as the comparison.

No additional phone recording is needed for that investigation. The Kaggle source remains a supplementary candidate pending clip/source/view review, not an automatic collection of correct-form labels.
