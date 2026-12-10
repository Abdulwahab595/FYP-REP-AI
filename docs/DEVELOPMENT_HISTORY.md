# Archived development notes

These are historical repository notes. Version labels and next steps below describe their original checkpoints. See the current [project overview](../README.md) and [work checkpoint](WORK_CHECKPOINT.md) for the present implementation.

# REP-AI mobile strength-exercise coach

## Current review snapshot

The Android source is **v0.24, with a separate uneven shoulder-press check**. The app opens with cards for bicep curls, squats and shoulder presses. Each coach uses the same camera-area rep counter, guidance card and Start/Finish controls, with a Review last set action when saved movement is available. All three exercises share a saved-set summary with per-check coverage, affected rep numbers and a next-set tip. Movement review puts saved feedback above the video/guide comparison and returns to the summary. Shoulder press now retains independent upward-extension and uneven-press results; a rep can have both issues. Each can remain unassessed.

The **Squat** card opens the direct squat mode at 0/8. It assesses projected thigh position with the geometric rule introduced in v0.19. The existing reference-setup mode remains accessible from the curl options menu.

The latest build passed 240 JVM tests. Native/Python uneven scoring matches, and earlier shoulder counting and extension results are preserved in regression replay. Fresh phone validation of uneven feedback is pending, together with the native summary/navigation and updated audible wording. Earlier saved sets are not rescored for the new error. See the [uneven-press implementation](UNEVEN_PRESS_V24.md), [code review guide](CODE_REVIEW_GUIDE.md), [correction wording](CORRECTION_WORDING.md) and [verification receipt](uneven-v24-delivery-receipt.json).

Open `android/` in Android Studio. To build and run the JVM tests from that directory, use `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` on macOS/Linux or `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` in PowerShell. The project pins its Gradle, Android plugin and Kotlin versions. Set up a local Android SDK with platform 34 and the matching build tools.

The repository includes source code, packaged model parameters, test fixtures and project evidence. Collection videos, generated pose/frame caches and local signing credentials stay in the collection workspace. Training scripts read the source locations specified by `ml/config/`; the original datasets must be supplied locally to reproduce a training run.

## Earlier development history

**Latest interface candidate: v0.18 squat movement review.** Parent output `REP-AI-v0.18-Squat-Movement-Review.apk` adds actual-video/selected-leg replay beside a phase-aligned illustrative squat. Build and 213 JVM tests pass; existing model assets are unchanged. The squat two-reference scoring setup is still present. The user chose a future reference-free general model; the separate v3 training candidate is not ready for deployment and needs fresh labelled recordings. See `docs/SQUAT_V18_REVIEW_AND_REFERENCE_FREE_PLAN.md` and `docs/squat-v18-delivery-receipt.json`. The report is unchanged.

**Current candidate: v0.17 shoulder-press coach.** The app includes the trained incomplete-upward-extension assessment, live bilateral press counting, spoken corrections, per-rep summaries, and recorded-person/pose review beside an illustrative shoulder-press reference. Full build and 211 JVM tests pass. The first phone set counted all eight observed movements: four normal results, three shortened-extension flags, and one visibly shortened rep left unassessed by the fixed uncertainty band. The user confirmed audible correction and actual-video/reference playback. This is one phone set, with wider validation still pending. Install the separate parent-output `REP-AI-v0.17-Shoulder-Press-Coach.apk` as an update. Existing curl/squat/pose model assets are unchanged. See `docs/SHOULDER_PHONE_V17_FIRST_SET.md`, `docs/SHOULDER_COACH_V17.md` and `docs/WORK_CHECKPOINT.md` for evidence and scope. This model checks incomplete overhead extension; it does not claim to assess uneven press or all shoulder technique. No report edits were made.

The milestones below are historical and retain their original deployment status.

**Current candidate, 7 October:** parent outputs `REP-AI-Curl-Coach-v0.9.apk` adds a setup checklist, voice toggle/Test voice, clearer live guidance and the structured set-results screen. All 136 direct/Gradle JVM tests, Android build/lint and update-signature checks pass; the model/counting/coaching core is unchanged. Phone rendering, playback and navigation still need a small usability check. Install as an update, select Right arm → Set up → Test voice; Cancel without recording for this first check. See `docs/coach-ui-v09-checkpoint-2026-10-07.md` and `docs/WORK_CHECKPOINT.md`. Two right-error recordings remain unavailable; no complete six-condition or population-accuracy claim.

**Earlier source checkpoint, 7 October:** a structured set-results dialog turns saved final decisions into counts, per-error coverage/uncertainty and one next-set tip. All 130 JVM tests and Android build/lint checks passed; five saved phone summaries matched audited results. Its internal build was not delivered; this work is now included in v0.9 above. See `docs/set-results-checkpoint-2026-10-07.md`.

**Delivered v0.8:** Iteration 2-trained models participate in spoken corrections and summaries via model/rule agreement with reliable evidence. Unknown/conflicting checks remain unassessed; missing models retain counting only. Fresh phone evidence covers four intended conditions plus one extra attempt; two right-error records remain unavailable in truncated exports. See `docs/phone-six-v08-audit-2026-10-07.md`. Do not describe all six conditions or broader population accuracy as verified.

The notes below are historical. Their deployment status and next steps describe those earlier versions, not v0.8.

**Latest checkpoint, 6 October:** v0.6 includes the two Iteration 2-trained classifiers and saves their per-rep outputs in experimental mode. Spoken coaching still uses the established rules. Raw-input Python/Kotlin parity and all 108 Gradle JVM tests pass; APK build/lint/update signature are verified. APK: parent outputs `REP-AI-Curl-Coach-v0.6.apk`. Next is one fresh six-normal-right-arm phone recording, then staged error/left-arm tests before learned feedback is enabled. See `docs/curl-mobile-model-v0.6-checkpoint.md`, `docs/curl-mobile-model-v0.6-validation.json` and `docs/WORK_CHECKPOINT.md`. Earlier paragraphs below preserve historical checkpoint states.

**Latest implementation checkpoint, 6 October:** the learned feature/scoring arithmetic is now in Android source and matches 2,062 Python reference comparisons. All 96 JVM tests pass. Capture preprocessing, quality adapter, production model loading and live integration are still pending; the installed APK is unchanged. Resume from `docs/WORK_CHECKPOINT.md`; details: `docs/learned-math-port-checkpoint-2026-10-06.md`. No new phone recording is required yet.

**Latest research checkpoint, 6 October:** a saved failure diagnosis led to two fixed issue-specific models trained from the original JSON (union 400 development reps). On existing phone replay they flag all five intended incomplete-extension reps, give no flags on six normal attempts, and flag four tracking-eligible elbow-moving reps with the fifth unassessed. All 65 Python tests pass. This remains a research candidate: same-person development cases are not independent accuracy evidence, old arm ambiguity persists, and the model is not in the APK. Next: exact Android feature/scoring parity, conservative integration, then a fresh phone test. See `docs/issue-model-training-checkpoint-2026-10-06.md` and `docs/WORK_CHECKPOINT.md`.

**Current research checkpoint, 6 October:** three fixed models trained on the original 400 development reps now take only the selected arm at inference. All 53 Python tests pass, but each model matches only 2/5 intended incomplete-extension phone labels; none is ready for mobile coaching. Owner confirms old `partial_range` intended incomplete straightening. Current APK remains v0.5. See `docs/single-arm-training-checkpoint-2026-10-06.md` and `docs/WORK_CHECKPOINT.md`. Next is a focused explanation of these phone transfer failures using existing data. No new recording or installation is needed for that step. The paragraphs below preserve earlier checkpoint states.

**Current research checkpoint, 5 October:** a fixed experimental model now trains on 400 original JSON reps and is saved offline. It matches 94/96 old stored labels but produces unwanted/mismatched labels on two of the recent phone cycles. Both-channel input depends on unreliable opposite-arm estimates; deployment remains unapproved. All 37 Python tests pass. Current APK is unchanged. Earlier feasibility experiments had also fitted classifiers; historical blanket statements of “no training” were too broad, while “no validated custom model in the app” remains accurate. See `docs/legacy-training-transfer-checkpoint-2026-10-05.md` and `docs/WORK_CHECKPOINT.md`. Reproduce from `ml`: `python tools/probe_legacy_transfer.py`.

**Latest phone checkpoint, 5 October 21:39:** six normal-attempt curls counted as six; owner confirms no spoken correction. All extension checks have no observed shortfall, five movement checks have no observed error, and rep 2 movement is borderline/unknown. Final rep resolves at Finish; holding adds no rep. Independent audit: `docs/phone-coach-normal-v05-2026-10-05.md` and `.json`. No app changes. Next is original Iteration 2 training-input/subset eligibility, with no additional phone recording needed for that step. Historical checkpoints below retain their original next-step descriptions; `docs/WORK_CHECKPOINT.md` controls the current resume point.

**Resume point, 5 October:** the fresh v0.5 elbow-movement phone recording has five completed cycles, four upper-arm warnings and one unassessed cycle due elbow confidence. The owner heard voice twice, consistent with repeat timing. Extension is unassessed in all five due wrist confidence. The earlier fix separates the required-joint quality gates without changing numeric thresholds. All 90 Gradle JVM tests and build/lint/update-signature checks passed before delivery. APK: parent outputs `REP-AI-Curl-Coach-v0.5.apk`. Next is a short normal-curl phone check for unnecessary warnings. See `docs/WORK_CHECKPOINT.md`, `docs/phone-coach-elbow-v05-2026-10-05.md` and `docs/curl-mobile-coach-v0.5-validation.json`. This is a rule-based preview; custom model training and broader validation remain unfinished.

The notes below preserve earlier checkpoints; statements about the installed app predate the v0.4 phone trial.

Updated 1 October 2026. Originals are preserved; this project contains a separate copy of the latest collector source, including its uncommitted changes.

**Development checkpoint, 4 October:** independent movement-cycle observation and per-cycle measurements now pass 53 direct Kotlin tests, including the existing four-phone-session replay. All three supplied videos were extracted and replayed locally (1,292 observations); the old counter reports 8/6/8 and the new observer 8/8/8 for correct/range/elbow-moving clips. These are development results with unconfirmed physical rep counts, not form-classification accuracy. The installed APK remains v0.3 and has no form-coaching feature yet. Resume from `docs/WORK_CHECKPOINT.md`; evidence is in `docs/curl-video-checkpoint.json` and `docs/curl-kotlin-test-report.json`. Logic checks are runnable with `android/tools/run_kotlin_checks.ps1`.

**Data evidence update, 4 October:** the owner confirmed that the original collector saved JSON only; source videos are unavailable. JSON itself is suitable for training, but old active-arm provenance, visibility and feature compatibility remain unresolved. The existing training-readiness hold remains; original files and the frozen snapshot are preserved for analysis. See `docs/training_data_decision_2026-10-04.md` for this bounded decision and the proposed intended-form capture step.

**Historical v0.3 build:** **REP-AI Curl**, version `0.3-curl-demo` (version code 3), updates the arm-check app using the same package `com.repai.dataset.armcheck` and verified matching signing certificate. It presents a large live counter, eight-rep progress bar, per-rep tone, selected elbow angle, timer, tracking/arm-selection guidance, and an automatically saved set summary. Recording export remains under the top-right More options menu. Body tracking uses the existing pretrained pose estimator; counting uses the same rule-based detector. No custom form classifier or correctness score is included.

Validation: 24 JVM tests passed, including replay of all 1,356 frames from the four real-phone recordings, matching every saved count, completion flag, active state and smoothed selected-arm angle. Android build and lint completed with no errors (77 warnings remain, primarily presentation/translation and existing dependency/API recommendations). APK signature and update identity verified; all 149 original source/data files remain unchanged. New UI and sound still require one physical-phone rehearsal. Evidence: `docs/curl_meeting_demo_validation.json`. Deliverable and short meeting guide are in the parent outputs folder.

The v0.2 diagnostic capture added explicit working-arm selection, selected-arm counting, continuous landmark/quality/timing capture and ZIP export. Original collector classes are retained unchanged; the initial source build record remains in `docs/checkpoint_validation.json`. The pre-demo Android source is backed up separately in the workspace's `work/pre-meeting-demo-source.zip`.

**1 October phone evidence:** received two right-arm side-view recordings from the owner's vivo V2438. The later session has 403 frames over 42.661 seconds, eight saved completions and eight prominent selected-arm flexion cycles. All right-arm quality checks pass. The poorly visible left elbow/wrist have median visibility 0.075/0.136 despite a left/right elbow correlation of 0.923, supporting the need to disregard low-quality opposite-arm estimates. The separate earlier attempt saved five completions. This is single-device counting evidence, not form-model validation. Await the matching left-arm check. Detailed evidence is in the parent outputs folder's `REP_AI_Right_Arm_Check_Analysis.md` and `.json`. Use side view with the selected arm nearest the camera; the earlier front-facing instruction was corrected.

**Left-arm follow-up, 1 October:** the left-selected recording has 367 frames over 39.116 seconds, eight completions and eight prominent selected-arm cycles; all selected-arm quality checks pass. The poorly visible right elbow/wrist have median visibility 0.047/0.100. An additional zero-count attempt had Right selected while exercising the left arm (owner confirmed); all 388 selected-right frames fail visibility while the left passes. This supports the quality gate and identifies a need for clearer wrong-selection guidance. The new export also contains byte-identical copies of both earlier right sessions; they are not extra trials. See parent outputs `REP_AI_Left_Arm_Check_Analysis.md` and `.json`.

Read `docs/arm_check_contract.md` for the new recording contract. Checkpoint 2 build/test and integrity evidence is recorded separately in `docs/arm_check_validation.json` (the historical pre-phone-test record). Both initial selected-arm phone checks have now been inspected. This does not establish form-coaching accuracy or resolve old recordings' missing side provenance. New diagnostic recordings must not be mixed into `ml/data/raw` or treated as verified training labels.

**Confirmed scope:** one participant (the owner), single-arm curls, some left and some right. Active arm is not recorded per session. No artificial opposite-arm data will be created. The current four-channel tensors are for auditing only; their use as the final model input is suspended.

Completed in checkpoint 1:

- Copied and hashed 70 Android source/configuration/assets files and all 79 original dataset files.
- Built the unchanged Android collector with its pinned Gradle 8.6, AGP 8.2.2 and Kotlin 1.9.22. Existing JVM test task passed; this is build validation, not live-camera validation.
- Added a reproducible source-hashed manifest and preparation pipeline. It includes the malformed-extension recording and excludes byte-identical copies from the candidate pool.
- Identified 496 candidate curl reps from 62 unique sessions. Reserved 50 sessions / 400 reps for development and 12 / 96 for later calibration. These are single-person session splits, not new-person evaluation.
- Marked 86 candidate reps for review using explicit signal/boundary heuristics. They have not been automatically deleted or relabeled.
- Added time-based complete-rep interpolation, training-partition normalization helpers, and explicit active-arm feature selection. Selecting one arm does not require or fabricate the other arm's features.
- Passed 25 Python checks covering data integrity, duplicate leakage, split consistency, interpolation, active-arm selection and preservation of manual review annotations.

**Key finding:** both saved elbow traces change by at least 30 degrees in 494/496 candidate reps. Median left/right trace correlation is approximately 0.98–0.99 in each class. None is an exact copied elbow trace. This describes stored estimates; it does not mean the owner performed two-arm curls or that both channels represent reliable physical motion.

Source review confirms separate left/right MediaPipe landmarks feed the two angle calculations. It also confirms that curl activation and counting depend on the LEFT elbow regardless of the physical arm being exercised. The cause and usable side of the paired traces cannot be established from angle-only files.

No new form model has been trained or deployed. The checkpoint 1 APK was the original collector; the current build is the separate diagnostic app. The first returned physical-phone recordings were inspected on 1 October, as described above.

Checkpoint 2 implementation and next evidence:

1. Implemented explicit Left/Right selection and persist the selected side.
2. Implemented selected-arm movement detection, phase and counting without overwriting raw left/right observations.
3. Implemented landmark visibility/presence, frame geometry, timing and ZIP export for the controlled check.
4. Initial right-only and left-only checks inspected. Next document legacy session eligibility based on defensible active-arm provenance and reconcile old/new angle definitions. Both checks show unreliable low-visibility far-arm traces; do not label a side solely from whichever saved range is larger. No further phone recording is required for this bounded checkpoint.
5. Resume baseline/TCN experiments only after the input decision is documented. Future new-person claims require additional participants.

No particular demo phone is selected yet. The current project minimum is Android API 24; compatibility and speed must be tested on real hardware rather than assuming every Android device will behave identically.

## Run the preparation and tests

From this project's `ml` directory, using Python 3.10 with the versions in `pyproject.toml`:

```powershell
$env:PYTHONPATH = 'src'
python -m repai_curl.cli prepare
python -m repai_curl.cli audit-arms
python -m pytest -q
```

Preparation refuses to silently overwrite a frozen manifest if its source hashes or settings change. Use a new output version for a new snapshot. Human entries in the active-arm review file are preserved on repeat audits.

Generated local files:

- `ml/data/prepared/v1/manifest.json`: sources, eligibility, provenance, provisional splits and review flags.
- `ml/data/prepared/v1/sequences.npz`: four-channel **audit** tensors; no verified active-arm targets.
- `ml/data/prepared/v1/reference_reps.json`: timestamp/interpolation parity fixtures.
- `ml/data/prepared/v1/review_queue.json`: heuristic review candidates, not confirmed errors.
- `ml/data/prepared/v1/arm_audit.json`: per-rep and per-session left/right signal measurements.
- `ml/data/prepared/v1/active_arm_review.json`: unresolved side assignments, requiring evidence.
- `docs/source_snapshot.json`: hash inventory of the imported originals.
- `docs/checkpoint_validation.json`: build, tests, counts and integrity verification.

Raw recordings, generated artifacts and local machine settings are excluded from Git. The raw snapshot is present locally for reproducibility. The source remains available independently at the original supplied paths.
