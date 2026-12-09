# Shoulder-press counter: verified core, integration pending

Historical counter milestone. Integration has since been completed in the v0.17 candidate; see `SHOULDER_COACH_V17.md`. The counter checks and their scope below remain unchanged.

The existing `ShoulderPressRepDetector` remains the entry point. Its original collection interface is preserved. A separate timestamped coaching interface extends the same bent-start → rise → peak/reversal → observed-return sequence. The coaching path counts a shortened press without requiring the full-extension angle used by form assessment.

## What changed

- `ShoulderPressMotionTracker.kt` uses elapsed time, time-aware smoothing and observed travel/return confirmation. A visible change in lower position can be confirmed by descent followed by a new rise.
- `ShoulderPressCounter.kt` prepares both physical arms using the same pixel-aspect-correct image angles as training. Hidden/missing/low-confidence joints interrupt the active movement; the other arm is not substituted.
- Finish never adds a repetition. Setup, idle, incomplete returns and tracking interruptions have explicit behavior. Mixing the old and new input interfaces without resetting is rejected.
- The actual observed low-angle anchor is retained separately from the recent feature-window start. This avoids including a long pre-press hold in a rep without shrinking its measured travel.

These are movement detection settings, not trained form thresholds. The frozen extension classifier is unchanged. Counting and form assessment remain separate.

## Verification

The production Kotlin sources were compiled and exercised on the JVM, using simple Android `PointF`/`Log` substitutes only for those platform types. The counting implementation was not replaced by a Python replica.

| Check | Recorded result |
|---|---|
| State, timing, geometry and quality tests | 19 passed |
| Original source-sample replays | 30/30 match assisted candidate counts |
| Interpolated 15 fps probes | 30/30 match |
| Interpolated 30 fps probes | 30/30 match |
| Legacy-interface comparison | All 180 saved replay results identical |
| Movement correspondence | All 681 completed events across the three cadences contain the corresponding audited peak; nearest-peak order preserved |
| Training/mobile geometry comparison | 3,874 frames; maximum mean-elbow difference 2.85×10⁻¹⁴ degrees; press-position decisions identical |

The 30 unique clips include 28 exercise recordings and two setup-only clips. One exact duplicate was excluded. There are 227 reviewed motion candidates in the exercise clips. Three normal clips contain nine candidates, so their output is not forced to the intended eight.

The interpolated cases reuse the original pose measurements. They are cadence-sensitivity checks, not additional participants, videos or fresh tracking measurements. Peak correspondence checks prevent a missed movement and an extra movement from cancelling out in the total count. These results are development verification, not live-camera accuracy.

## Compatibility with the frozen model

Original raw source-frame angles inside the new causal event windows were scored in Python with the unchanged exported model. Of 227 completed source-sample movements, 226 received an assessed result agreeing with the intended recording label and one remained unassessed. There were no assessed disagreements. The unassessed movement is incomplete recording 18, rep 6: error score approximately 0.7907, within the fixed 0.2–0.8 uncertainty band. It is not labelled correct and the band was not adjusted.

This check includes previously explored development recordings and changed cycle windows. It does not replace the sealed model evaluation, establish new independent performance, or verify Kotlin model arithmetic. The original 48-example reserved-recording results retain their original preparation and scope.

## Reproduce and continue

From the workspace root, run `work/replay-shoulder-coaching.ps1`, saving its console output to `work/rep-ai/shoulder-coaching-counter-check/verification-console.log`, then run `work/verify-shoulder-counter.py`. Replays, causal-window details and `verification-receipt.json` are saved under that check directory. Do not rerun the legacy baseline-generation script against modified sources; use its preserved baseline output.

Next: port the frozen scoring math and feature/quality policy, verify the 58 exported fixtures, then connect the live shoulder mode, spoken correction, summary and review. No shoulder APK has been built from this work. Fresh phone testing is required after integration. No report edits were made.
