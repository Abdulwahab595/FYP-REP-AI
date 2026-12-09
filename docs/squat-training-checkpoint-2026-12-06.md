# Squat-depth training checkpoint — 6 December 2026

## Completed milestone

A first feature-based squat-depth classifier is trained and frozen. All 28 unique source videos were decoded and processed with the exact Android lite pose asset. Native percentile/scoring arithmetic has been added and verified against Python. This is an **offline research and native-arithmetic checkpoint**, not a delivered live squat-coaching APK.

Existing curl implementation/defaults/assets are unchanged. The delivered app is still `REP-AI-Curl-Coach-v0.14-Local-Video-Playback.apk`. Its review was previously reported working by the owner. The new `SquatDepthMath.kt` is not wired into the UI/camera/coaching flow; trained squat parameters are not packaged in Android assets.

## Source and preparation

- Source: `C:/Users/abdul/Downloads/Squats dataset`.
- Actual inventory: 14 Correct files, 15 ShallowSquat files. S3/S4 are exact duplicates; exclude S4 through the manifest, without deleting it.
- 28 nonduplicated videos, 224 owner-expected physical reps. One trainer; phone held steady by hand. No unseen-person training/evaluation group exists.
- 29,926 original frames decoded; 3,895 observations retained at approximately 8 Hz. All 28 original clips completed decoding. Source MOVs remain unchanged.
- Apply the 90-degree metadata rotation. Some MOVs begin around -1.667 ms: subtract only the constant first-PTS origin; preserve true time intervals and record source time. No FPS-based clock fabrication or mirroring.
- Keep all 33 original normalized landmarks, presence/visibility, source frame identity, image dimensions and timestamps. Use the reliable visible leg, pinned for the entire recording. Never fabricate a hidden opposite leg.

Raw pose caches and local audit images: `ml/data/squat/v1/poses` and `frames`. Source hashes are in each pose cache; original size/mtime and whole-recording membership are frozen in `manifest.json`.

## Frozen experiment and measurement contract

`ml/config/squat_depth_v1.json` allocates **9 fitting, 2 validation, 3 final-test original videos per class**, before fitting. Previously explored i2/S2 are fitting clips. Entire original videos stay in one partition, and duplicate source hashes are checked. Features/scaling are never fitted on test data.

Pre-fit addendum `ml/config/squat_observer_v1.json` selects the existing causal `CurlCycleObserver` algorithm with separate squat settings. Original curl settings/callers are unchanged. The algorithm observes knee flexion/return without requiring a clinically prescribed absolute depth. It never forces eight completions, completes a leading fragment, or manufactures a completion on Finish.

The scalar learned input is the **linear P10 of raw selected-leg pixel-scaled knee angles during an observed complete cycle**. Geometry uses width and height, not uncorrected normalized-coordinate angles. Confirmation frames after the measured endpoint cannot leak into the feature. Features exclude low-confidence/invalid landmarks, inconsistent geometry, insufficient samples, tracking gaps and insufficient reliable evidence around the bottom.

These are measurements of projected depth under the supported camera setup, not a medical or overall correct-form assessment. Camera-facing direction/background are not classifier inputs, but projection/camera differences can still confound the data.

## Label audit and usable examples

Development data yielded 141 complete observed cycles and 107 quality-eligible features. Three additional fitting windows in `Correct/i10.mov` (cycles 3–5) were visually ambiguous small/partial bends, despite the intended Correct folder category. They remain excluded, not relabelled. The owner later said they were intended full-depth squats; this statement is saved in `owner-followup-after-fit.json`, without changing the frozen experiment.

The fit uses **91 cycles: 45 reference-depth, 46 shallow, from 17 original fitting videos**. Validation retains 13 eligible reference examples and **zero eligible shallow examples**: S1/S7 fail quality. Preserve and report this failure. Its apparent 100% reference-only accuracy cannot validate a two-class coach.

Labels are owner/trainer-intended folder labels with assistant bottom-frame consistency screening. They are not independent clinical per-rep ground truth. Some videos appear to have leading/trailing fragments, and simple physical-count checks sometimes disagree with the stated eight. The expected-rep totals are owner-reported, not independently established for every video. Do not explain every count difference as either a model error or a clipping error without further evidence.

## Learned model and evaluation

Class-balanced logistic regression, C=1, max_iter=2000; equal total sample weight per original fitting recording. Weighted scaler and all parameters use fitting data only. Export scalar arithmetic matches the estimator exactly across the angle domain.

| Parameter | Value |
|---|---:|
| Feature mean | 118.55464750505718 |
| Feature scale | 23.250494557673704 |
| Coefficient | 3.439278532822565 |
| Intercept | 0.20204986290011676 |

Zero-logit boundary is about 117.189 in this P10 feature. **This is a learned category boundary, not a recommended anatomical knee angle.** Sigmoid scores are uncalibrated; margin 0.8 is a decision policy, not a measured confidence guarantee.

Three-fold whole-video cross-validation within fitting data: mean macro-F1 **0.93849**. Individual folds are small and class-imbalanced; preserve their supports and full matrices. Fitting-set accuracy is 89/91, not 100%.

After model freeze, the six reserved videos were audited and evaluated once:

| Stage | Number |
|---|---:|
| Owner-expected physical reps | 48 |
| Complete cycles observed | 34 |
| Quality-eligible classifier inputs | 27 |
| Policy-assessed cycles | 23 |
| Tracking/quality exclusions among observed cycles | 7 |
| Model-margin abstentions | 4 |

Raw classifier confusion matrix (rows/columns reference, shallow): `[[14,0],[0,13]]`. Accuracy and F1 are 1.00 **on these 27 eligible same-person cycles only**. Selective assessed matrix is `[[12,0],[0,11]]`. Assessment coverage is 23/34 = 67.6% of observed cycles and 23/48 = 47.9% of owner-expected reps. These are coverage figures, not end-to-end accuracy. A simple fitting-median boundary also classified these 27 examples correctly; no superiority over simple rules is established.

No new-person accuracy, clinical validity, live-phone accuracy or working squat UI is established. **Do not lead a presentation with “100% squat-coach accuracy.”** The model separates the checked examples; counting/quality coverage is the more urgent remaining engineering issue.

## Verification

- 12 new Python tests pass: pixel/mirror geometry, hidden-leg rejection, observed feature bounds, unreliable bottom, gaps/geometry changes, source-copy/split leakage, recording weighting, fit-only partition, scalar export, uncertainty/coverage, grouped folds, missing-class metrics and low-rate abstention.
- Native motion helper checks pass for eight-cycle reference/shallow traces, causal prefixes, ordered bounds, stillness, interrupted tracking and Finish behavior.
- Actual native `SquatDepthMath.kt` matches Python on **1,976 score/policy/P10 cases**, including real observed windows and an angle-domain sweep. This is numerical parity, not 1,976 independent model-accuracy samples.
- Android `:app:testDebugUnitTest` succeeded: **146 tests, zero failures/errors**, including the original curl checks and three new native-math tests. No new APK was assembled or delivered.

## Important deployment blocker: sampling and coverage

The current quality contract requires at least three reliable samples within ±200 ms of the bottom. A 4 Hz input cannot satisfy that rule, even with nine otherwise reliable samples over a two-second rep; an explicit test preserves this abstention. Earlier curl phone video ran around 3.8 Hz with encoding enabled. **Do not silently connect the classifier to that stream and promise useful live corrections.**

Next work must measure/improve the live capture/inference rate or validate a versioned rate-tolerant representation/quality policy on development recordings. Do not lower confidence thresholds just to display more results. Counting must be checked separately from the depth classifier; capture leading/trailing stillness, tracking interruptions and final-rep handling must be verified. New camera/quality/model changes require a new experiment version, and the v1 test videos are now explored.

Then connect squat-specific capture, pinned-leg measurements, cycle buffering, learned inference, conservative voice feedback, summaries and review to Android while retaining curls. Validate on a person excluded from training under a fixed side view. Squat reference animation/review integration still needs implementation and technique review. Shoulder press remains deferred by the owner.

## Resume files

- Configs: `ml/config/squat_depth_v1.json`, `squat_observer_v1.json`.
- Preparation/audit: `ml/tools/prepare_squat_videos.py`, `audit_squat_dataset.py`, `ExportSquatCycles.kt`, `export_squat_cycles.ps1`.
- Features/training: `ml/src/repai_squat/features.py`, `training.py`; `ml/tools/train_squat_depth.py`.
- Native arithmetic: `android/app/src/main/java/com/repai/dataset/armcheck/SquatDepthMath.kt`; `ml/tools/VerifySquatMath.kt`.
- Immutable model: `ml/data/squat/v1/model/frozen-model.json` (freeze-time metadata remains unchanged); final evaluation is in the separate `final-test-evaluation.json`.
- Audits: `features_development.json`, `features_test.json`, `label-review-development.json`, `label-review-test.json`, `owner-followup-after-fit.json`.
- Evidence figure: `ml/data/squat/v1/model/frozen-test-evidence.png`.
- Detailed work/scripts/fixtures: `work/rep-ai/squat-readiness-2026-12-06/`; Kotlin helper receipts/classes: `work/squat-kotlin-checks/`.
- Build log: `work/squat-native-tests-2026-12-06.log`.

Use the global Python 3.10 for sklearn/pytest, and `work/curl-video-env/Scripts/python.exe` for MediaPipe extraction. Extraction resumes per complete cached video. Fitting and final-test CLIs deliberately reject overwriting the frozen v1 experiment. Preserve existing data/results and use a new version for further changes.
