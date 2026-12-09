# Independent uneven shoulder-press check — v0.24

The front-view shoulder coach now checks uneven press separately from its existing incomplete-upward-extension assessment. Both results are saved for each completed press and return. A rep can have both errors. Weak tracking and uncertain scores remain unassessed per check.

## Implementation

`ShoulderUnevenInputAdapter` measures the simultaneous absolute left/right elbow-angle difference at every reliable observation in the completed cycle. Its linear P90 supplies the selected feature. Angles use processed pixel geometry. Both shoulders, elbows, wrists and hips need confidence of at least 0.6; there must be at least six actual samples, observed cycle bounds and no gap over 350 ms. Missing measurements never become zero asymmetry.

`ShoulderUnevenModel` verifies the exact exported asset bytes and feature contract. A weighted-standardized logistic classifier produces an uncalibrated error score. Scores at or below 0.2 indicate no uneven issue observed, scores at or above 0.8 indicate uneven press, and the interior band stays unknown. This is a temporal summary over paired observations, not a TCN or an independently validated timing-only classifier.

The original extension model, counting thresholds, CameraX/MediaPipe pipeline and recording encoder are preserved. New `shoulder-coach-v2` records retain the second model's provenance, input quality, score and final state. Version-one sets remain readable and are never retrospectively scored; review explicitly says the uneven check was not performed.

The saved-set summary shows separate check coverage and affected rep numbers. Review retains those saved states beside the user's recording/pose and the existing movement guide. Initial selection includes uneven-only flagged reps. Voice uses either the relevant single correction or one combined correction, with the existing freshness, cooldown, target priority and per-rep consumption.

## Evidence and scope

Only approved `Unevenpress/1.MOV` through `12.MOV` were processed. The recordings show unequal arm heights/extensions; both leading sides appear. They came from the same performer as the original shoulder controls. Distinct timing-only errors were not separately labelled. Real completed-cycle measurements were used; no invented motion JSON was used for fitting.

Partitions were fixed by whole source recording before pose-feature review. Candidate comparison used training grouped cross-validation and a separate validation group. Fitting/scaling excluded reserved recordings. The selected one-feature candidate was sealed before reserved scoring; no weights, feature choices or thresholds were tuned on the explored reserved results.

The controlled reserved assessment contains 37 reliable completed cycles: confusion matrix `[[24, 0], [0, 13]]`, rows supplied label and columns prediction, ordered no uneven issue / uneven press. All 37 are outside the uncertainty band. This describes one-performer, recording-disjoint development results; it does not establish accuracy on new people or the live app.

The original comparison evaluator reused extension-specific state names and miscounted unknown results in coverage. The audit corrected the evaluation labels/filter while preserving the original model bytes, predictions, split and selected candidate. Validation coverage is **35/40**, with five unknowns. `comparison-audited.json`, `selection-seal-audited.json` and `test-evaluation-verified.json` are authoritative. Original files remain historical evidence only; see `evaluation-correction.json`.

The causal counter recovered 91 completed cycles from 96 intended new movements. Early, interrupted or unfinished movements were not forced into the count. Those limits remain visible in the local intake/replay receipts and are separate from classifier scores on eligible cycles.

## Integration checks

- All 240 JVM tests passed; lint has zero errors and 143 warnings. The device-test APK compiled; instrumentation was not run on a phone.
- All 211 prepared cycles match between Python and native Android feature, score and decision calculations. Maximum feature delta is 1.43e-14 degrees and score delta is 1.12e-16.
- Thirty older shoulder recordings retain all 227 earlier counts and extension results. The earlier mixed phone set retains eight reps and adds no uneven warning. This compatibility probe is not a new uneven ground-truth trial.
- Eight native review cases passed desktop checks for both/error-specific/unknown/older results, rep selection, pose display and controls. Real saved phone and squat videos still play with pose overlays at half speed. Thirty-two summary spacing-reference cases passed. Summary previews are HTML layout references, not Android device screenshots.
- APK assets match the source; earlier curl, squat, pose and extension assets are unchanged. Package and signer match the earlier app, allowing an update.

## Required phone check

Install `outputs/REP-AI-v0.24-Uneven-Press.apk` over the existing app. Make one front-view set of eight controlled presses: reps 1–3 normal, 4–5 shortened upward extension, 6–8 uneven. Use a fixed phone, show both arms/hands and hips, and return to the bent-arm starting position after each press. Keep any deliberate error small and controlled. Do not add extra reps to compensate for a different displayed count.

Finish; inspect both check cards and affected reps. Open Review movement and confirm actual recorded video on the left and shoulder guide on the right. Report which correction was heard, the physical count and intended-error rep numbers; export the shoulder ZIP. A rep may receive both findings. This single check can also confirm the pending native summary/navigation and updated spoken wording.

No report or presentation content was changed.
