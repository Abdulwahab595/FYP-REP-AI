# Frontend progress

The app is being improved in stages for the live demonstration and everyday use.

## Step 1 — Exercise selection

v0.20 opens with Bicep curl, Squat and Shoulder press cards. The cards use still illustrations from the app's reference renderer. Camera access starts when a coach is opened. The Squat card selects the direct-depth flow. Coaches opened from selection provide an Exercises return button.

The APK build and all 222 JVM tests passed. Source hashes and packaged assets were compared with v0.19. Two navigation instrumentation tests compiled with the device-test APK; their device execution is pending. The user's phone screenshot confirms that the selection screen renders clearly. The local layout reference was checked at small widths and larger text sizes.

For the first phone check, open each exercise and use Exercises to return. This checks the selection flow without recording a set.

## Step 2 — Live coaching screens

v0.21 gives all three coaches a shared native layout: exercise title, compact setup, camera with rep count and progress, guidance card, and matching Start/Finish buttons. Setup controls hide during a set. The selected side and elapsed time appear over the camera. Saved movement can be opened directly with Review last set, including the previous saved set after reopening a coach. The existing summary remains available in More.

This step preserves the counting, assessment, recording, speech policies and review calculations. Review preparation disables conflicting actions. Save retries keep the save action available and prevent starting a new set.

The build, all 222 JVM tests and lint passed with no errors. Frozen source inputs and APK assets were compared with v0.20. A separate HTML spacing reference passed 18 small-width/state checks; it is not a native Android rendering test. The user subsequently checked the phone and reported that the live-screen layout looks fine. This confirms the UI check without adding a new quantified counting or form-assessment result.

The implementation and verification receipt is `live-ui-v21-delivery-receipt.json`. Step 1's receipt remains in `home-v20-delivery-receipt.json`.

## Step 3 — Saved results and movement review

v0.22 gives every exercise the same saved-set summary: rep count, per-check outcomes and coverage, affected rep numbers, a next-set tip, and a fixed Review movement action. Additional result notes expand on request. The visible unknown note makes clear that unassessed reps are not marked correct. Summary content is derived from saved final decisions; replay does not rescore the exercise.

Review now shows saved feedback before the comparison, labels the illustration as Movement guide, and identifies unassessed or partly assessed reps in the picker. The native Summary return button replaces the old platform-styled bar. Closing movement review returns to the summary for all three exercises. Dialog ownership is cleared before background cleanup so that dismissing review cannot reopen a summary while leaving the activity.

All 228 JVM tests passed, including six new saved-summary checks. Lint has no errors. Browser checks covered five native review payloads, actual video in three cases, pose fallback, picker labels, overlays and half-speed playback. Twenty HTML spacing-reference cases cover the native summary design; they do not replace a phone rendering check. Models, counters, recording, voice policies and review playback calculations are unchanged.

Phone confirmation is pending. Open an existing set with Review last set, tap Summary, inspect the cards, then open Review movement and return. No fresh exercise recording is required for this UI check. The verification receipt is `set-ui-v22-delivery-receipt.json`.

## Step 4 — Specific spoken corrections

v0.23 makes the curl extension cue refer to arm straightening, the shoulder-press cue refer to arm extension, and the direct squat cue refer to the existing thigh-parallel depth target. The direction-neutral upper-arm cue is retained. Shared text keeps the spoken correction, summary tip and saved-rep guidance consistent. Earlier squat records keep guidance appropriate to their saved assessment mode.

Eligibility, error priority, freshness windows, cooldowns, repeated-event handling, voice controls and TTS dispatch remain unchanged. The curl speech-record validator continues to match the final assessment's correction. This step adds no new model or error category. Report and presentation files are unchanged.

All 228 JVM tests passed, with zero failures/errors/skips; lint has no errors. Every edited build input was reconstructed from the v0.22 source using a recorded substitution list. All APK assets match v0.22. Five native saved-result comparisons retain counts, final states, coverage, rep selection, pose coordinates and replay timing while allowing guidance text to change. Browser checks passed five review cases and twenty summary spacing-reference cases. The summary references are not native phone screenshots.

The latest APK contains the v0.22 summary, so both pending phone checks can use this update. Existing saved sets suffice for inspecting the summary and revised guidance. Hear the new corrections during the next live set when their matching findings occur. The verification receipt is `voice-v23-delivery-receipt.json`; wording is documented in `CORRECTION_WORDING.md`.

## Following steps

1. Confirm the saved-results layout, review navigation and new correction wording on the phone.
2. Add uneven-press assessment when requested, after the current interface and coaching flows are stable.
3. Continue the separate general squat-classifier development and broader live-user validation work.
