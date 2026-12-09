# First v0.17 shoulder-press phone test

Source: `Downloads/REP_AI_shoulder_sets.zip`, SHA256 `054e442e39496abafa552aea530a006f698aa612f3094ad93cebac2c8ddef092`. It contains one complete JSON session and its actual MP4. The app was v0.17 on a vivo V2438, Android 35, using the GPU without fallback. The packaged trained model hash matches the frozen shoulder-extension model.

## Observed result

| Physical movement seen in the video | App result |
|---|---|
| Reps 1–4: near-full overhead extension | Four reference-extension results; no form corrections requested |
| Reps 5–7: shortened upward extension | Three incomplete-extension flags |
| Rep 8: also visibly shortened | Unassessed: model-margin uncertainty |

Eight distinct up-and-return cycles were counted during capture. Finish added no repetition. The last return was followed by a brief bent-arm hold. The saved count stayed eight, and assessment closed after rep eight.

The eighth result is a remaining assessment-coverage gap, **not** evidence that all shortened movements were detected. Its raw feature was 118.78465 degrees and its uncalibrated error score was 0.779526. That lies inside the unchanged 0.2–0.8 uncertainty band. Tracking was clear; the cause was model-margin uncertainty, not a hidden arm or missing data. It was not labelled correct.

For this one set, seven of eight counted reps received a form assessment. All four normal reps received no extension flag; three of the four shortened reps were flagged and one was unassessed. These observations are not population accuracy, a new training confusion matrix, or validation of all shoulder-press errors.

## Voice and user review

Two correction requests, after reps 5 and 7, were accepted by TextToSpeech: “Press a little higher with control.” The spacing agrees with the six-second cooldown. An eighth-rep target announcement was also requested. The user confirmed hearing the correction; the record alone establishes requests, not that every request was audible.

The user separately confirmed that their actual video on the left and the shoulder-press reference on the right both appeared and played on the phone. Native review preparation selects rep 5 initially and provides video ranges for all eight reps.

## Technical checks

- The ZIP passed its integrity check. All 128 MP4 frames decoded at 480×640. Decoded timestamps match the recorded video clock from 0 to 38,851 ms. All eight rep windows are covered by the video.
- Four video frames were dropped while the encoder was busy; there was no saved encoder failure or video issue. Capture retained 259 pose observations, with a median interval of 150 ms and maximum interval of 250 ms.
- Geometry quality passed for all 259 observations. Every scored rep window had clear selected joints (minimum confidence above 0.96) and no model-measurement gap above 151 ms. This is measurement availability, not a claim of pose-estimation accuracy.
- Replaying the real phone frames through the actual compiled Kotlin session reproduced all movement events, rep boundaries, features, scores, decisions and assessment-close time **exactly**. Independent Python geometry/P90/scoring also agrees.
- Eight peak frames were visually inspected, including a full-size eighth-peak view. The first four extensions and four later shortened movements are visible. The model and fixed margins were not changed in response to this test.

## Preservation and remaining scope

Detailed receipts, native review payload, contact sheet and extracted source files are under `work/rep-ai/shoulder-phone-validation/054e442e3949/`. The saved validation fixture is under `ml/data/development/shoulder_phone/v17_first_mixed/`; it is excluded from the frozen training/validation/test manifest and must not be silently added to fitting. The original model evaluation remains unchanged.

This confirms the first complete phone workflow with one explicitly unassessed shortened rep. Broader camera/user conditions and milder/borderline errors remain to be evaluated. The exact participant relationship to the original training performer is not established here; do not claim a new-person benchmark. No further manual action is required to complete this audit, and no report edits or APK changes were made.
