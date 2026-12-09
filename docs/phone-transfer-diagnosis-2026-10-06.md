# Phone transfer diagnosis — 6 October 2026

The three saved sequence models reproduce their earlier outputs exactly. No fitting, relabeling or threshold change was used in this diagnosis. Evidence is `ml/data/development/phone-transfer-diagnosis-v1/report.json`; reproduce with `python tools/diagnose_phone_transfer.py` from `ml`.

## Findings

1. **Shoulder values interfere with the extension decision.** All five incomplete-extension phone reps have median normalized shoulder angles of 14.3–17.3 degrees. For the old partial-range training label, the saved-left median is 9.5 degrees (10th–90th percentile 3.7–13.1) and saved-right median is 4.7 (1.6–8.2). The phone's shoulder-motion spans are only 2.9–6.3 degrees. A larger absolute angle is not the same as a moving elbow. The current full-sequence classifier can use both, so it can confuse a changed pose/camera baseline with a different class.

2. **The exact saved-model arithmetic supports that concern.** Shoulder-channel contributions pull against the partial-range label for all 15 model/phone-rep combinations. In eight of the nine misclassified combinations the elbow-channel contribution points toward partial range, while the shoulder contribution and intercept overturn it. For example, pooled model rep 2 has elbow contribution +4.26 and shoulder contribution -6.12, yielding a -1.92 margin against partial range after the intercept. These are standardized-input contributions relative to the training mean, not causal proof about human form.

3. **Motion timing and curl depth also differ.** The old partial-range tensors reach their smallest elbow angle at median 61% of the saved window (10th–90th percentile 52–68%); phone attempts reach it at 16–42%. Their smallest normalized elbow angles are 36.2–39.3 degrees versus old medians 68.1 left / 65.7 right. A model using 32 absolute time positions can learn this unrelated curl-depth/timing pattern. Both old and current boundaries are algorithmic. The old collector includes start gating and completion buffering; the new coach preserves a completed return. This observation does not establish segmentation as the sole cause.

4. **Do not blame a claimed 30 fps.** Original JSON says 30 fps, but actual median frame gaps in partial-range training reps are about 82 ms; the recent range phone session is about 80 ms. Sequence smoothing must follow observed timestamps. Coordinate differences remain: old features use normalized x/y, while the app's form rules use aspect-corrected pixel angles. Existing legacy JSON cannot fully reconstruct the old image geometry.

All inputs and earlier model artifacts remain hash-identical. Previously reported quality and view exclusions are retained. There is still only one participant; these are development diagnoses, not new accuracy measurements.

## Decision for the next fixed experiment

Use separate learned error signals with measurements directly relevant to each error. For extension, use the robust angle reached during the return, excluding the starting posture. For upper-arm motion, use the change in the shoulder angle rather than its absolute offset. This removes the demonstrated cross-channel interference by construction and reduces dependence on timing at 32 individual positions. It does not repair uncertain old arm assignment or establish generalization.

Fit only on original JSON development sessions, using both saved views as correlated half-weight observations without claiming either was the active arm. Train extension on `correct` versus `partial_range` and movement on `correct` versus `elbow_moving`; do not assume that a different error label certifies absence of the other error. Freeze this experiment before reading results. Keep the earlier models and failures. The six existing recordings remain development checks. Any successful candidate still requires mobile preprocessing parity, conservative issue-specific quality handling and a fresh physical-phone test before it can control coaching.
