# REP-AI strength exercise coach

REP-AI is an Android application for camera-based bicep-curl, squat and shoulder-press coaching. It combines pose landmarks, movement over time, repetition counting, exercise-specific assessment, spoken guidance and saved movement review.

## Open the project

For a VS Code walkthrough, open [REP-AI.code-workspace](REP-AI.code-workspace), then [Start here](docs/START_HERE.md). The workspace uses this existing source folder and keeps generated build/cache folders out of the Explorer view.

For Android development, open the [android](android/) folder in Android Studio. Both routes use the same source.

## Project structure

| Folder | Purpose |
| --- | --- |
| [android](android/) | Phone screens, camera/pose capture, movement processing, assessment, speech, recording and review. Includes the model assets used by Android. |
| [ml](ml/) | Python feature preparation, model fitting, evaluation and export code, with versioned model artifacts. |
| [docs](docs/) | Code maps, implementation notes and saved verification evidence. |

## Current application

The current implementation is **v0.26-squat-motion**. The home screen offers three exercises. Each coach supports live counting/guidance, a saved per-rep summary and review of the recorded performer with saved pose landmarks beside an illustrative exercise guide. Review displays saved decisions; playing a recording does not create a new assessment.

| Exercise | Live checks and decision path |
| --- | --- |
| Bicep curl | Incomplete downward arm straightening and upper-arm movement. Trained issue classifiers participate through model/rule agreement and measurement-quality checks. |
| Shoulder press | Incomplete upward arm extension and uneven press. Separate trained classifiers retain independent results, so a rep can have both issues or an unassessed check. |
| Squat from the home card | Side-view depth geometry and a near-standing movement safeguard. Counting does not require correct depth. Trained squat assets also serve the older reference mode; the newer general trained candidate remains a separate research artifact. |

The current squat safeguard excludes the recorded setup-count error while preserving genuine very shallow squats in regression checks. The earlier subtler squat-depth cases remain unresolved. See the [counting update](docs/squat-motion-v26-delivery-receipt.json) and [general-model phone audit](ml/models/squat_general/v6/phone-audit.json).

The latest application build passed **251 JVM software tests**, APK/signature checks and lint with no errors. These checks verify application behavior and arithmetic; model evaluation has its own stated data and scope.

## Find implementation and training logic

Use the [code review guide](docs/CODE_REVIEW_GUIDE.md) to find the launcher, live processing, trained parameters, coaching decisions and movement review. The [work checkpoint](docs/WORK_CHECKPOINT.md) records the current delivery and remaining work. Earlier notes are retained in [development history](docs/DEVELOPMENT_HISTORY.md).

The generic pose estimator is packaged as a MediaPipe task. Custom trained classifier parameters are exported separately as JSON assets. Saved exercise-session JSON files contain observations and results; they are different from the classifier parameter files.

## Build and check

With the project's Android SDK and JDK configured, run from `android/` in PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

For the Python code, dependencies are pinned in [ml/pyproject.toml](ml/pyproject.toml). Preparation and training entry points are listed in the code review guide. Source videos, generated datasets/caches, built APKs and local signing credentials are excluded from Git; reproducing a training run requires its corresponding local inputs.
