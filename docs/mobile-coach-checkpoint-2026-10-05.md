# Mobile coach integration — 5 October 2026

## Scope

Version 0.4 connects the existing observer, pending-return resolver, per-rep measurements and provisional two-error assessor to Android capture. No custom-trained form classifier has been added. Pose Landmarker remains the pretrained body tracker; the feedback rules are a development baseline. Original JSON/video files and frozen training manifests are unchanged.

## Behavior

- Choose one physical arm. Start asks for a fixed tripod side view with that arm nearest the camera and shoulder, elbow, wrist and hip visible. The user can confirm this setup or use count-only mode. View confirmation is a user declaration; automatic view verification and body-turn detection are not implemented. Incorrect declarations or subsequent turning can produce misleading feedback.
- A five-second countdown precedes capture. The new observer drives the live count, including short-return curls that the old counter could merge. A detected movement is not a correctness judgment. The old detector and old phone replay checks remain separately preserved.
- Per-rep feedback waits for the return to resolve, often as the next curl begins. Continued lowering after a pause is included in that rep's measurement window. Text shows one prioritized correction; optional device speech repeats the same correction no more frequently than eight seconds. A speech engine/language must be available on the phone.
- Tracking issues take priority over corrections. Assessment has stricter quality requirements than counting. Ambiguous outcomes remain UNKNOWN independently for each error; there is no overall good/bad-form score.
- Eight is a target, not an automatic save. The app announces the target and asks the user to finish lowering, hold, then tap Finish. This avoids freezing an unfinished eighth return. Counts can exceed eight if the user continues. Only a fresh stable explicit Finish can resolve the final pending return. Walking toward the phone or losing tracking can leave it unassessed; this is expected conservative behavior.
- Time/frame limits, backgrounding and errors save an interrupted set. Finish never invents another completed rep. The set summary separates flagged, assessed and unassessed counts for each error. Export includes older recordings plus the new coach records.

## Evidence and provenance

`CurlCoachSession.kt` owns a fixed arm/session identity and snapshots raw observations. The `curl-coach-v1` JSON schema records setup declaration, observer configuration, full assessment profile, count/assessment methods, raw frames, observed events and per-rep return/measurement evidence. It uses a new schema rather than relabeling old `arm-check-v1` recordings. Results from supplied videos remain development regressions, not independent accuracy estimates. Manual review found view cautions in those videos; conditional tests must not be described as camera-view validation.

Session tests exercise all three supplied landmark streams, the late-lowering range example, arm isolation, count-only outcomes, clock-origin translation/stale stops, partial stops, continuing past eight and exported provenance. Android checks use the standard separate test module; earlier pure-runner test nullable assertions were adjusted for that compilation boundary without changing their expected behavior.

Build reproduction: `android/tools/build_coach_preview.ps1`. Keep `GRADLE_RO_DEP_CACHE` pointed at the existing user cache and preserve `work/curl-android-home/debug.keystore`. The app retains `com.repai.dataset.armcheck`; version code increases to 4. Final build/test/lint/signature evidence is recorded in `docs/curl-mobile-coach-validation.json` when packaging completes.

## Exact next checkpoint

Install the v0.4 APK as an update and run one ordinary eight-rep right-arm side-view set. Check count, audible/text cues, Finish, summary and ZIP export. Inspect that phone recording before requesting further trials. Then use short separate incomplete-extension/elbow-motion tests plus wrong selection, poor view, interruption and left-arm checks. Do not claim broad accuracy or start another large dataset/model package before resolving observed mobile failures.

No physical phone or emulator was connected for this build. Runtime camera orientation, device speed, speech, layout, background/resume and export require the phone trial. Training-data arm ambiguity, feature mismatch and broader generalization remain separate unresolved model-development work.
