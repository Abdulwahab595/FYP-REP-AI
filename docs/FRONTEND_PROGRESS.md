# Frontend progress

The app is being improved in stages for the live demonstration and everyday use.

## Step 1 — Exercise selection

v0.20 opens with Bicep curl, Squat and Shoulder press cards. The cards use still illustrations from the app's reference renderer. Camera access starts when a coach is opened. The Squat card selects the direct-depth flow. Coaches opened from selection provide an Exercises return button.

The APK build and all 222 JVM tests passed. Source hashes and packaged assets were compared with v0.19. Two navigation instrumentation tests compiled with the device-test APK; their device execution is pending. The user's phone screenshot confirms that the selection screen renders clearly. The local layout reference was checked at small widths and larger text sizes.

For the first phone check, open each exercise and use Exercises to return. This checks the selection flow without recording a set.

## Step 2 — Live coaching screens

v0.21 gives all three coaches a shared native layout: exercise title, compact setup, camera with rep count and progress, guidance card, and matching Start/Finish buttons. Setup controls hide during a set. The selected side and elapsed time appear over the camera. Saved movement can be opened directly with Review last set, including the previous saved set after reopening a coach. The existing summary remains available in More.

This step preserves the counting, assessment, recording, speech policies and review calculations. Review preparation disables conflicting actions. Save retries keep the save action available and prevent starting a new set.

The build, all 222 JVM tests and lint passed with no errors. Frozen source inputs and APK assets were compared with v0.20. A separate HTML spacing reference passed 18 small-width/state checks; it is not a native Android rendering test. Phone layout and the camera overlays still need confirmation. Open each coach and try Review last set when saved movement exists; a fresh physical set is not required for this layout check.

The implementation and verification receipt is `live-ui-v21-delivery-receipt.json`. Step 1's receipt remains in `home-v20-delivery-receipt.json`.

## Following steps

1. Improve saved results and the movement-review flow after the live layout is checked on the phone.
2. Refine spoken correction wording around each supported error.
3. Add uneven-press assessment after the current interface and coaching flows are stable.
