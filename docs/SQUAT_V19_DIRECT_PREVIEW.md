# Direct squat preview v0.19

The direct preview is built and verified on saved recordings. Physical-phone testing remains pending.

## Install and open

Install outputs/REP-AI-v0.19-Direct-Squat-Preview.apk as an update. The package and signing certificate match the earlier app. On the curl screen, open More, then Squat depth · direct preview. Select the body side nearest the fixed camera and confirm full-body framing. Start set shows 0 / 8.

Stand tall briefly and wait for Ready. The first completed squat is rep 1. After eight confirmed reps, assessment stops while capture continues until Finish. Finish opens the saved summary, including per-rep results and Review movement.

## Scoring and saved evidence

This mode uses the frozen projected-thigh geometric depth rule from the four-video pilot. It does not use either rejected logistic candidate. The median thigh vertical fraction is extracted from reliable observations within 200 ms of the observed bottom and converted to degrees above horizontal. Up to 12 degrees is the reached-depth category, 18 degrees or more is shallow, and the interval between is uncertain. Existing whole-cycle measurement quality applies, plus at least three reliable bottom observations and at most 200 ms between bottom support samples.

Records use squat-coach-v3. Each rep saves its reference_free_decision with the bottom measurements, angle and result. The depth_rule field records the rule ID, frozen source hash and thresholds. Numeric classification probabilities are null because this is a geometric decision. Versions v1/v2 remain readable.

## Completed checks

- 222 JVM tests passed, including nine new mode/regression cases, with zero failures/errors/skips.
- Gradle APK, unit-test, instrumentation-APK compilation and lint succeeded. Lint has 127 warnings and no errors.
- The native Android session counted all 32 prerecorded reps, used zero setup reps, and reproduced all 16 reached-depth and 16 shallow outcomes.
- Scalar angles and cycle times match Python, maximum angle difference 3.56e-15 degrees.
- The actual speech policy generated corrections for each shallow clip, none for either normal clip, and one target announcement per clip. These are generated speech intents, not audible device tests.
- Native review payloads played all four original videos with overlays, half speed, rep selection and 320/360/720-pixel layouts in a desktop browser.
- APK signing and package/version were checked. Source inputs were hash-frozen through the build. Existing curl/shoulder sources and trained model assets were verified against v0.18.

## Fresh phone check

Use a fixed side view and perform eight squats, alternating normal depth and clearly shallow depth. Wait briefly in standing before starting and return to standing after each rep. Confirm count, hear the depth cue, tap Finish, and review a shallow rep. Export the squat ZIP from More to inspect native measurements, saved video and speech attempts. Corrections have an eight-second cooldown, so every shallow rep need not produce a separate spoken cue.

Build tools, replays and receipts are under work/rep-ai/squat-v19. The receipt is also docs/squat-v19-delivery-receipt.json. The prerecording results cover the supplied side-view clips and establish implementation parity. Broader user/camera accuracy and live device execution remain to be evaluated. Report and presentation metrics were not updated.

