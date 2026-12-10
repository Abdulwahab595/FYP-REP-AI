# REP-AI code review guide

Open [REP-AI.code-workspace](../REP-AI.code-workspace), then [START_HERE.md](START_HERE.md). Current source corresponds to **v0.26-squat-motion**. The application opens with exercise selection and supports live coaching, saved summaries and recorded-person comparison review for bicep curls, squats and shoulder presses.

## Entry points and live flow

The launcher is declared in [AndroidManifest.xml](../android/app/src/main/AndroidManifest.xml) and implemented by [ExerciseSelectionActivity.kt](../android/app/src/main/java/com/repai/dataset/armcheck/ExerciseSelectionActivity.kt). Its `coachIntent` function selects the exercise activity. Earlier collection code remains in the project; the current launcher and exercise-specific capture classes identify the active app path.

Files in the following table are in `android/app/src/main/java/com/repai/dataset/armcheck/` unless another location is given.

| Review question | Open these files |
| --- | --- |
| Where does the app start, and how is an exercise selected? | `ExerciseSelectionActivity.kt` |
| Where are the shared live controls and camera preview? | `CoachScreenLayout.kt`; `ArmCheckActivity.kt`, `SquatCoachActivity.kt`, `ShoulderCoachActivity.kt` |
| Where are camera frames processed and MediaPipe landmarks obtained? | `ArmCheckCapture.kt`, `SquatCoachCapture.kt`, `ShoulderCoachCapture.kt` |
| How does current curl counting work? | `CurlCoachSession.kt` → `CurlPendingReturn.kt` → `CurlCycleObserver.kt` |
| How are curl features and learned results calculated? | `CurlRepMeasurements.kt`, `CurlLearnedInput.kt`, `CurlLearnedMath.kt`, `CurlLearnedModels.kt` |
| Where are final curl coaching decisions made? | `CurlCoachingPolicy.kt` and `CurlFormAssessment.kt` |
| How does shoulder-press counting work? | `ShoulderCoachCore.kt`, `ShoulderPressCounter.kt`; `rep/ShoulderPressMotionTracker.kt` in the parent package |
| Where are the two shoulder-press checks? | `ShoulderExtensionModel.kt`, `ShoulderUnevenModel.kt`, called from `ShoulderCoachCore.kt` |
| How does the home-card squat flow work? | `SquatCoachCapture.kt`, `SquatReferenceSession.kt`, `SquatReferenceFreeDepth.kt` |
| Where is the squat setup-movement counting safeguard? | `SquatMotionGuard.kt`, enabled in direct capture; related settings and record types are in `SquatCoachCore.kt` |
| Where is correction wording and speech dispatch? | `CoachCorrectionText.kt`; speech policies in the coach files; dispatch in each exercise activity |
| Where are saved results turned into user-facing summaries? | `CoachSetSummary.kt`, `CoachSetSummaryDialog.kt` |
| Where is the selected recorded rep prepared for comparison? | `CurlMovementReview.kt`, `SquatMovementReview.kt`, `ShoulderMovementReview.kt`, `CurlMovementDialog.kt` |
| Where are the review controls and illustrative references? | `android/app/src/main/assets/curl_review/` |
| Where is checked latest-set sharing prepared? | `SavedSetExport.kt`, called by `SquatCoachActivity.kt` |

## Trained artifacts and their active paths

Assets are in `android/app/src/main/assets/`.

| Artifact | Role |
| --- | --- |
| `pose_landmarker_lite.task` | Pretrained MediaPipe landmark estimation. |
| `curl_issue_models_v1.json` | Custom curl issue parameters. Native scoring participates through model/rule agreement. |
| `shoulder_extension_model_v1.json` | Custom incomplete-upward-extension classifier parameters. |
| `shoulder_uneven_model_v1.json` | Separate uneven-press classifier parameters. |
| `squat_depth_preview_v1.json`, `squat_reference_depth_v1.json` | Trained assets used by the older reference-based squat path. The home Squat card selects direct geometry and motion validation. |

The general trained squat candidate under `ml/models/squat_general/v6/` is separate from the APK's active direct squat assessment. Its [phone audit](../ml/models/squat_general/v6/phone-audit.json) explains why it has not replaced current scoring. A packaged asset's presence alone does not establish that a particular screen uses it.

## Training and export entry points

| Area | Entry points |
| --- | --- |
| Curl issue fitting and portable export | `ml/tools/probe_issue_features.py`, `ml/src/repai_curl/issue_features.py`, `ml/tools/export_android_issue_models.py` |
| Shoulder extension | `ml/tools/prepare_shoulder_videos.py`, `ml/tools/train_shoulder_extension.py`, `ml/src/repai_press/` |
| Shoulder uneven press | `ml/tools/prepare_shoulder_uneven.py`, `ml/tools/train_shoulder_uneven.py`, `ml/src/repai_press/uneven.py`, `ml/src/repai_press/uneven_scoring.py` |
| Squat preparation and earlier classifier | `ml/tools/prepare_squat_videos.py`, `ml/tools/export_squat_cycles.ps1`, `ml/tools/train_squat_depth.py`, `ml/src/repai_squat/` |
| Separate general squat research | `ml/tools/train_squat_general_v6.py`, `ml/config/squat_general_v6.json`, `ml/models/squat_general/v6/` |

Python preparation and fitting produce learned parameters. Kotlin applies the relevant exported parameters on the phone. The current direct squat rule and motion guard are a distinct code path.

## Results, uncertainty and review

Counting, form assessment and speech are separate stages. Weak or borderline evidence can remain unassessed. Curl coaching requires the configured model/rule agreement; the shoulder checks retain independent results and can coexist. Speech policies use freshness, cooldown and target-announcement rules, so one flagged rep does not necessarily produce one spoken sentence.

Saved session records retain rep boundaries, measurements, final results and speech-request evidence. A successful speech request alone does not prove that the entire sentence was heard. Summary and review display the saved decisions. Video replay does not run a new assessment, and the animated reference is an illustrative guide.

## Verification evidence

The latest app build passed **251 JVM software tests** with no failures, errors or skips. Tests are under `android/app/src/test/`. The current [delivery receipt](squat-motion-v26-delivery-receipt.json) records build, signing, saved-record regression and compatibility checks. Device tests under `android/app/src/androidTest/` were compiled separately; their compilation is not a physical-device test result.

Software test counts describe checked logic and arithmetic. Model accuracy, precision, recall and F1 belong to the corresponding saved evaluation, with its stated labels, splits and scope.
