# v0.9 coaching interface candidate — 7 October 2026

Version 9 / `0.9-curl-coach-ui` combines the previous structured results screen with clearer setup and live guidance. It is ready for a small phone usability check, not a claim of completed visual or population validation.

## What changed

- Setup is a scrollable checklist: stable support, chosen side toward the camera, required visible joints, one working arm and a lowered starting position. Side view still requires the user's confirmation; it is not automatically verified.
- Setup includes a spoken-coaching toggle and **Test voice**. The sample explicitly announces a voice check. It only runs while setup is open, the Activity is resumed, the speech engine is ready and no recording/countdown/save/export is active. It stops on dismissal, starting a set, disabling voice or backgrounding. It is not a model cue and is never written into an exercise's speech log. The screen says requested, not played/heard. Media-volume buttons control media audio.
- Main-screen labels show setup/countdown/live/count-only/saving stages. Raw elbow-angle telemetry is replaced by selected arm and elapsed time. Tracking problems, final-model/rule corrections and uncertain checks are highlighted as attention states. Existing freshness and tracking/target priorities are retained; count-only does not show residual form corrections.
- The structured results screen from the previous checkpoint is included: real count/target, two issue cards, assessed/unknown coverage, one tip and Next set through normal setup. Extra reps are not capped at eight. No overall form score is invented.
- Export progress tells the user to keep the app open and wait for copying to finish. The ZIP-writing logic is unchanged; this does not establish a fix for the earlier incomplete received files.

## Verification and limits

**136 direct JVM tests and 136 Gradle JVM tests pass**. Six new tests cover tracking priority, freshness/stale cues, unknowns versus clear results, count-only/missing-model behavior, Finish guidance at target, and idle/foreground/engine gates for the setup voice sample. Android build and lint pass (0 errors, 81 warnings). The four additional warning occurrences are `SetTextI18n` in the programmatic English UI, not count/model errors.

All 31 source hashes from the original v0.8 pure-core runtime still match, as do all 35 freshly compiled test-runtime source hashes. Relative to the previous UI checkpoint, existing main files change only in Activity and the capture metadata's version string. Capture is otherwise byte-identical. Models, counting, return handling, quality thresholds, decision policy and exercise speech timing are unchanged. The packaged model exactly matches the frozen Iteration 2 asset; test recordings are not packaged. Previous five-record/41-rep summary parity evidence carries forward because the review class is unchanged; no new phone results are inferred.

No connected Android device or configured emulator AVD was available. Actual layout, small-screen/large-text scrolling, voice playback and Next set navigation remain unverified on a device. Known validation gaps remain the two missing v0.8 right-error records, mixed-form rehearsal and broader people/view/direction coverage. No retraining or new accuracy claim.

## Delivery

APK at workspace `outputs/REP-AI-Curl-Coach-v0.9.apk`, **62,673,297 bytes**, SHA256 `acec631c22bda233214266fc0397a8721ae9fec79e64c450301a6162e9487de8`. Package `com.repai.dataset.armcheck`; code 9 / name `0.9-curl-coach-ui` verified from actual APK. Signature verifies and matches prior delivery: certificate SHA256 `c4604fc0115e32ebfbe76d443f2f1eb87699452e676b16f9573556206c082ebc`. Install as an update to preserve existing recordings. v0.8 delivery remains unchanged.

Evidence: `docs/curl-ui-v09-tests-2026-10-07.json` and `curl-ui-v09-validation-2026-10-07.json`; workspace `work/coach-ui-v09-2026-10-07` contains pre-change backup/hashes, Activity diff, package/signature outputs. Build log `work/curl-ui-v09-build-2026-10-07.log`; validation helper `work/validate_ui_v09.py`. Source/evidence snapshot `work/curl-ui-v09-checkpoint-2026-10-07.zip`, verified receipt beside it; includes the preceding results-stage source as well. APK remains separate.

## Exact next small phone step

Install v0.9 over the existing app. Select Right arm, tap **Set up**, scroll the checklist if needed and tap **Test voice** with spoken coaching enabled. Confirm the sample can be heard and the setup controls are visible/reachable. Tap **Cancel**; no exercise recording needed for this first check. Then one short set can verify live guidance, the results dialog/scrolling and Next set. Keep later right-error validation explicitly pending rather than repeating damaged exports blindly.
