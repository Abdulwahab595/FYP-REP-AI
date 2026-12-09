# Frontend progress

The app is being improved in stages for the live demonstration and everyday use.

## Step 1 — Exercise selection

v0.20 opens with Bicep curl, Squat and Shoulder press cards. The cards use still illustrations from the app's reference renderer. Camera access starts when a coach is opened. The Squat card selects the direct-depth flow. Coaches opened from selection provide an Exercises return button.

The APK build and all 222 JVM tests passed. Source hashes and packaged assets were compared with v0.19. Two navigation instrumentation tests compiled with the device-test APK. Device execution of those tests and the native screen's phone layout are pending. The local layout reference was checked at small widths and larger text sizes.

For the first phone check, open each exercise and use Exercises to return. This checks the selection flow without recording a set.

## Following steps

1. Improve the live coach screens with consistent camera, count, guidance and Start/Finish controls.
2. Make saved results and movement review easier to find and use.
3. Refine spoken correction wording around each supported error.
4. Add uneven-press assessment after the current interface and coaching flows are stable.

The implementation and verification receipt for this UI step is `home-v20-delivery-receipt.json`.
