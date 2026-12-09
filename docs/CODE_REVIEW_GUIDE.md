# REP-AI code review guide

Start with the current Android entry points and their tests. The app source corresponds to v0.19. Its direct squat mode is ready for the first fresh phone trial.

| Review area | Main files |
| --- | --- |
| Exercise navigation and curl coach | `android/app/src/main/java/com/repai/dataset/armcheck/ArmCheckActivity.kt` |
| Curl counting, learned scores and coaching decisions | `CurlRepDetector.kt` in the `rep` package, and `CurlLearnedMath.kt`, `CurlCoachingPolicy.kt` in `armcheck` |
| Shoulder-press session and coaching UI | `ShoulderCoachCore.kt`, `ShoulderCoachActivity.kt` and related `Shoulder*` files in `armcheck` |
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
- Shoulder-press extraction and fitting use `ml/tools/prepare_shoulder_videos.py`, `ml/tools/train_shoulder_extension.py` and `ml/src/repai_press/`. The packaged model checks incomplete overhead extension.
- Squat extraction, cycle segmentation and fitting use `ml/tools/prepare_squat_videos.py`, `ml/tools/export_squat_cycles.ps1`, `ml/tools/train_squat_depth.py` and `ml/src/repai_squat/`.
- The current direct squat preview uses projected-thigh geometry. It keeps its rule metadata in the saved session. The exploratory general logistic-regression candidate requires further validation and is separate from this preview.

## Review questions

Check that counting and depth assessment remain separate, weak or borderline measurements remain unassessed, and Finish cannot manufacture a completed rep. The direct mode should count its first completed squat as rep 1 and freeze assessments after eight. Check that the summary and movement review display the saved per-rep decisions and that voice cues come from fresh shallow-depth findings.

The latest build passed all 222 JVM tests with zero failures, errors or skips. The native implementation reproduced 8/8 reps in each of the four supplied videos and matched the saved Python geometry calculations. The desktop review loaded the actual videos with landmarks, rep selection and half-speed playback. See `squat-v19-delivery-receipt.json` for the saved results and their scope.

The next device check uses a fresh side-view set of eight alternating normal-depth and shallow squats. It verifies live camera sampling, audible corrections, recording save and Android review playback.
