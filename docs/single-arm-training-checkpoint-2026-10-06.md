# Single-arm training checkpoint — 6 October 2026

Three fixed experimental models were trained using the original Iteration 2 JSON. They can read only the selected working arm in a new recording, so live input no longer needs the unreliable hidden arm. **None is ready to control mobile feedback:** every variant matches the intended incomplete-extension label on only 2/5 recent phone reps. Current v0.5 APK and its rule-based coaching remain unchanged.

## Owner clarification

The owner answered: “Did not lower/straighten the arm fully.” This establishes the intended condition for original `partial_range` recordings in `incomplete_extension`. Evidence: `legacy-range-owner-confirmation-2026-10-06.json`. It resolves collection intent, not the working arm, tracking reliability or actual form of each old repetition. Old raw files, labels, manifests and historical reports remain unchanged; earlier “intent pending” statements describe the earlier state.

## Fixed experiment

Configuration: `ml/config/single_arm_probe_v1.json`. Three variants were declared before inspecting their results; there was no parameter search or winner selected from the phone/video outcomes.

- Saved-left: old left elbow and shoulder channels.
- Saved-right: old right elbow and shoulder channels.
- Pooled saved views: both recorded pairs as correlated views of each repetition, weight 0.5 each. This is 800 channel views of **400 physical reps**, not 800 independent reps. Neither saved channel is asserted to be the physical working arm.

All variants use the same 50 development sessions / 400 reps, 32 time-interpolated positions, training-only weighted StandardScaler, and balanced LogisticRegression (C=1, max_iter=2500, seed=17). Each deployment-shaped research input contains selected elbow/shoulder normalized-coordinate angles only. The 12 separate legacy sessions / 96 reps were previously explored and are not a fresh test.

New recordings receive a causal five-observation mean before window slicing. Videos use current `CurlCycleObserver` and `CurlPendingReturn` source compiled for this export, not stale cached classes. Existing pose traces are reused. Phone windows are their saved resolved returns. The final incomplete-range video cycle stays UNKNOWN (`return_not_settled`) and is excluded, not assigned an invented endpoint.

## Observations

These are agreements with stored labels or the owner's intended condition, **not independently verified form accuracy**.

| Training variant | Legacy left-view agreement /96 | Legacy right-view agreement /96 | Old reps where views disagree /96 |
|---|---:|---:|---:|
| Saved-left | 87 | 84 | 19 |
| Saved-right | 63 | 90 | 35 |
| Pooled saved views | 83 | 89 | 20 |

An old repetition appears in both evaluation views; these columns cannot be added as independent examples. The differences show sensitivity to the saved channel, not which channel is anatomically correct.

| Development recording | Saved-left agreement | Saved-right agreement | Pooled agreement | Cycles passing two-angle research screen |
|---|---:|---:|---:|---:|
| Phone: six normal attempts | 5/6 | 6/6 | 6/6 | 6/6 |
| Phone: five incomplete-extension attempts | 2/5 | 2/5 | 2/5 | 5/5 |
| Phone: five elbow-moving attempts | 5/5 | 5/5 | 5/5 | 0/5 |
| Correct development video | 8/8 | 8/8 | 8/8 | 8/8 |
| Incomplete-range development video | 7/7 | 7/7 | 7/7 | 4/7; eighth unresolved |
| Elbow-moving development video | 8/8 | 8/8 | 8/8 | 0/8 |

Saved-left wrongly labels normal phone rep 6 as elbow movement relative to the owner's report. On incomplete-extension phone reps, saved-left predicts elbow movement on 1/2/4; saved-right predicts correct on 1/2/4; pooled predicts elbow movement on 1/2/3. Those mismatches remain visible in the saved report. Selecting the model that happens to label all six normal reps correctly would not resolve its incomplete-extension failures.

The research screen requires selected shoulder/elbow/wrist/hip visibility and presence at least 0.8, finite in-frame coordinates, no gap over 500 ms, and no recorded view caution. It includes the four preceding observations that contribute to smoothing. It does not automatically verify side view or form. Recent phone elbow attempts fail the two-angle screen due wrist confidence; the current app can still assess upper-arm movement using its separate shoulder/elbow/hip gate. All elbow-video cycles and range-video cycles 1/4/5/8 retain their earlier view cautions. Forced outputs on those cycles are diagnostic results, not eligible coaching decisions. No claim about learned elbow coaching follows from their apparent agreement.

For context, the earlier four-angle model matched 5/6 normal, 4/5 intended incomplete-extension and 5/5 elbow phone labels, but every phone window depended on unreliable opposite-arm input. That earlier report remains intact. Removing that live dependency is an architectural improvement, but these three simple sequence models do not establish a reliable replacement. Both tests used the same already-examined person's recordings.

## Validation and preservation

All 53 Python tests pass. New checks cover correlated-view weighting, no active-arm guessing, independence from missing/invalid opposite-arm data, left/right selection, causal smoothing, history-aware quality, invalid/out-of-frame evidence, unresolved windows and phone identity. The numeric model exports reproduce estimator labels on 192 legacy channel views plus 39 resolved development cycles per model (231 predictions each); this is export parity, not extra test subjects or Android runtime parity.

The runner checks reconstruction of all 496 frozen sequences, whole-session train/evaluation separation, source/video/replay hashes, current resolver provenance, and preservation of frozen files and the prior baseline. Final source/APK/original integrity and snapshot verification are recorded in `single-arm-training-validation-2026-10-06.json`. No Android build rerun was needed for this research-only change; the prior 90 JVM tests remain historical evidence.

Reproduce in order from the project root:

```powershell
./ml/tools/export_research_returns.ps1
cd ml
python tools/probe_single_arm.py
python -m pytest -q
```

Exporter uses the already installed Kotlin compiler/libraries listed by the workspace's earlier compiler manifest. Model artifacts and full per-rep results: `ml/data/development/single-arm-probe-v1/`. No new pose extraction or downloads are needed. Backup: workspace `work/single-arm-probe-v1-checkpoint.zip`.

## Next bounded step

Trace the incomplete-extension phone failures against the original training inputs: compare full rep boundaries, timing, normalized versus pixel geometry, and elbow/shoulder trajectories. Save one explanatory diagnostic without retraining a grid or tuning to these examples. Then decide whether a simpler per-rep representation with separate error outputs has sufficient evidence for a new fixed experiment. Keep old working-arm uncertainty explicit. Fresh short validation will be required after any candidate and preprocessing are frozen; it must not reuse these development examples as a new test. No new recording or APK installation is needed for this diagnostic.
