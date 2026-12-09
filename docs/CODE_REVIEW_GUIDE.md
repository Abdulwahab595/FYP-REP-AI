# REP-AI code review guide

Start with the current Android entry points and their tests. The app source corresponds to v0.24, with exercise selection, a shared live coaching layout, consistent saved-set summaries, exercise-specific correction wording and separate extension/uneven shoulder-press checks.

| Review area | Main files |
| --- | --- |
| Exercise-selection screen and coach destinations | `android/app/src/main/java/com/repai/dataset/armcheck/ExerciseSelectionActivity.kt` |
| Shared camera, count, guidance and action layout | `android/app/src/main/java/com/repai/dataset/armcheck/CoachScreenLayout.kt` |
| Saved final results, coverage and affected rep numbers | `CoachSetSummary.kt`, `CoachSetSummaryDialog.kt` and `CoachSetSummaryTest.kt` in `armcheck` |
| Shared correction wording | `android/app/src/main/java/com/repai/dataset/armcheck/CoachCorrectionText.kt` |
| Exercise navigation and curl coach | `android/app/src/main/java/com/repai/dataset/armcheck/ArmCheckActivity.kt` |
| Curl counting, learned scores and coaching decisions | `CurlRepDetector.kt` in the `rep` package, and `CurlLearnedMath.kt`, `CurlCoachingPolicy.kt` in `armcheck` |
| Shoulder-press session and coaching UI | `ShoulderCoachCore.kt`, `ShoulderCoachActivity.kt` and related `Shoulder*` files in `armcheck` |
| Independent uneven-press feature, pinned model and uncertainty | `ShoulderUnevenModel.kt` and `ShoulderUnevenTest.kt` in `armcheck` |
| Squat mode selection, capture and summary | `SquatCoachActivity.kt` and `SquatCoachCapture.kt` in `armcheck` |
| Direct and reference squat session | `SquatReferenceSession.kt` in `armcheck` |
| Direct squat geometry and recorded rule metadata | `SquatReferenceFreeDepth.kt` in `armcheck`, and `ml/config/squat_direct_depth_v1.json` |
| Motion-cycle observation | `CurlCycleObserver.kt` in `armcheck`, with squat settings in `SquatCoachCore.kt` |
| Recorded-person comparison review | `SquatMovementReview.kt`, `ShoulderMovementReview.kt`, `CurlMovementReview.kt` and `CurlMovementDialog.kt` |
| Bundled review interface and animated reference | `android/app/src/main/assets/curl_review/` |
| Trained parameters used on the phone | `android/app/src/main/assets/` |
| Focused direct-mode regression cases | `android/app/src/test/java/com/repai/dataset/armcheck/SquatReferenceFreeTest.kt` |

## Training and feature preparation

- Bicep-curl fitting uses `ml/tools/probe_issue_features.py` and `ml/src/repai_curl/issue_features.py`. `ml/tools/export_android_issue_models.py` prepares the portable model bundle.
- Shoulder-press extraction and fitting use `ml/tools/prepare_shoulder_videos.py`, `ml/tools/train_shoulder_extension.py` and `ml/src/repai_press/`.
- The separate uneven check uses `ml/tools/prepare_shoulder_uneven.py`, `ml/tools/train_shoulder_uneven.py`, `ml/src/repai_press/uneven.py` and `uneven_scoring.py`.
- Squat extraction, cycle segmentation and fitting use `ml/tools/prepare_squat_videos.py`, `ml/tools/export_squat_cycles.ps1`, `ml/tools/train_squat_depth.py` and `ml/src/repai_squat/`.
- The current direct squat preview uses projected-thigh geometry. It keeps its rule metadata in the saved session. The exploratory general logistic-regression candidate requires further validation and is separate from this preview.

## Review questions

Check that counting and depth assessment remain separate, weak or borderline measurements remain unassessed, and Finish cannot manufacture a completed rep. The direct mode should count its first completed squat as rep 1 and freeze assessments after eight. Check that the summary and movement review display the saved per-rep decisions and that voice cues come from fresh shallow-depth findings.

The latest build passed all 240 JVM tests with zero failures, errors or skips. Software checks cover repetition counting, Python/Kotlin geometry consistency, saved feedback and comparison-review playback. The v0.24 source and APK checks are recorded in `uneven-v24-delivery-receipt.json`. The two shoulder checks remain independent, preserve uncertainty and share the existing speech freshness/cooldown policy. Summary and review display saved decisions; older sets explicitly retain an unchecked uneven result. Raw-rule results do not override final unknown decisions.

Device checks cover live camera sampling, audible corrections, recording save and Android review playback. The user confirmed v0.21's live-screen layout. Fresh uneven-press phone feedback, the native summary/navigation and the latest audible wording still need confirmation.
