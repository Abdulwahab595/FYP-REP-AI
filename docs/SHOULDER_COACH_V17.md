# Shoulder-press coaching candidate v0.17

The frozen incomplete-overhead-extension model is now integrated into the Android app. The earlier shoulder repetition detector remains the entry point, with its timestamped coaching extension. The original collection interface and all existing curl/squat model assets are preserved.

## App flow

Open the existing REP-AI app → More (⋮) → Shoulder press. Use a fixed **front view**, with both arms, hands, head and hips visible. Confirm the short setup checkbox and tap Start set. The count starts after a briefly observed bent-arm starting position. A completed press and return counts even when upward extension is incomplete.

The model assesses extension after each completed movement. The screen displays that saved result; spoken corrections use “Press a little higher with control.” Corrections have a six-second cooldown, so they do not repeat on every error rep. The eighth-rep announcement retains an extension correction if needed. Tracking/model uncertainty does not produce a correct label or a form correction.

After eight counted reps, assessment closes while raw capture continues until Finish. Phone handling cannot add a ninth rep or change earlier results. Finish saves an actual video, ordered landmarks, movement boundaries, feature, model score, decision and speech-request outcome. It never promotes an unfinished movement into a rep. The summary lists results for each counted rep and separates unassessed movements.

Review movement opens the recorded person with saved bilateral landmarks on the left and an authored shoulder-press reference on the right. It has rep selection, play/pause/restart, half speed and skeleton visibility. If video is unavailable, it uses a labelled recorded-pose fallback. Playback retains saved results; it does not perform a new prediction. The reference moves at its own pace, without claiming frame alignment or technique certification.

## Implementation

- `ShoulderPressRepDetector.kt` / `ShoulderPressMotionTracker.kt`: shared earlier detector entry point and explicit coaching cycle path.
- `ShoulderPressCounter.kt`: bilateral tracking and pixel-aspect-correct geometry.
- `ShoulderExtensionModel.kt`: pinned model loading, raw mean-elbow P90 preparation, linear percentile and standardized logistic score.
- `ShoulderCoachCore.kt`: session boundaries, eight-rep limit, uncertainty, per-rep saved results, summary and speech policy.
- `ShoulderCoachCapture.kt`: CameraX frames, MediaPipe VIDEO inference, GPU/CPU fallback, existing asynchronous local-video encoder and atomic JSON save/retry.
- `ShoulderCoachActivity.kt`: live screen, saved-summary restore, voice control, export and review navigation.
- `ShoulderMovementReview.kt`: recorded-person/pose review adapter. Existing bundled review assets gain a shoulder branch; the curl branch remains available.

The app reads the exact frozen model bytes: `shoulder_extension_model_v1.json`, SHA256 `c37f88616f9a84eb360fa50b889da567c209d6611d3f26890ee3820698184e09`. No refitting or margin adjustment occurred during integration. The training export's integration-status flag is historical metadata; runtime integration is documented here and in the delivery receipt.

The sigmoid value is an uncalibrated error score. The fixed 0.2–0.8 interior band remains unassessed. This assessment targets incomplete upward extension, not uneven pressing or every shoulder-press error. Validation on the supplied recordings came from one performer; wider live-user performance remains unestablished.

## Completed checks

- Full Android build, test APK compilation and lint completed. **211 JVM tests passed**, zero failures/errors/skips. Lint: zero errors, 131 warnings (including existing translation/API/style recommendations). Instrumentation tests were compiled, not executed on a device.
- The 34 shoulder tests cover movement/timing/quality, geometry, all 58 frozen score fixtures, uncertainty, mixed sets, missing models, target freeze, save/decode, speech cooldown/staleness, and review results/bilateral landmarks.
- Native Kotlin session/feature/model replay on 30 unique clips: 227 completed movements. Python/Kotlin feature delta ≤2.85×10⁻¹⁴ degrees and score delta ≤1.15×10⁻¹⁶; decisions identical, including the one unassessed movement. These are explored development clips, not new independent accuracy evidence.
- Desktop checks exercised actual native review payloads, real source video through the same local-blob playback approach, bilateral overlays, uncertainty display, rep selection, play/pause, speed and skeleton controls. No page errors; no horizontal overflow at 320/360/720 px. Reference elbow geometry/framing checked at 121 motion positions. Screenshots were visually inspected.
- Existing curl review branch smoke-checked; all full-project regression tests pass. Existing curl/squat/pose assets are byte-identical to v0.16. The update package and signing certificate match the installed app identity. The report PDF is unchanged.

These checks do not establish physical-phone camera accuracy, audible speech, encoder support or Android WebView playback on every phone.

## Next required manual step

Install `outputs/REP-AI-v0.17-Shoulder-Press-Coach.apk` as an update. Perform one exact eight-rep front-view set: first four intended normal presses, last four deliberately shortened upward presses. Do not add extra reps if the displayed count differs. Finish and inspect the saved summary and review. Export the shoulder sets/videos ZIP for analysis, reporting which spoken correction was heard. New-person, mixed/error-severity and broader device validation remain subsequent work.

## Saved evidence and reproduction

`work/rep-ai/shoulder-app-integration/delivery-receipt.json` (also copied into docs) records APK/model hashes, frozen source hashes, test/lint totals, parity and browser scope. Build log: `work/shoulder-v17-build.log`; unit XML/lint reports: Android `app/build/`.

Build: `work/build-shoulder-coach.ps1` uses cached/offline dependencies and freezes source hashes. Local test processes may require permission to communicate. Core replay: `work/check-shoulder-integration.ps1`. Native review export: `work/export-shoulder-review.ps1`; browser check: `work/check-shoulder-review.cjs`. Delivery verification: `work/verify-shoulder-delivery.py`.

No report content or figures were edited. Supplied old report text about uneven-press results still needs separate user approval before replacement with the actual incomplete-extension work.
