# Two-error assessment — completed 5 October 2026

Implemented `CurlFormAssessment.kt` with independent outcomes for incomplete extension and upper-arm/elbow movement: PRESENT, NOT_OBSERVED, or UNKNOWN. There is no overall correct/perfect-form verdict. Confirmed issues map to one prioritized short correction: lower the weight further with control, or keep the upper arm steady by the side.

This is a configurable rule-based development baseline, not a newly trained form classifier. It advances the one-week usable-coach goal while preserving the unresolved custom-model work. Numerical margins were selected after examining development examples; they are not clinical or universal limits. Full configuration is retained in each result so different settings cannot share indistinguishable provenance.

## Input and uncertainty contract

- Use a resolved pending-return result and measurements ending at its actual `returnTimestampMs`, including any lowering after the observer's original endpoint. Incomplete windows are rejected.
- Require caller-supplied supported-side-view eligibility; default is UNVERIFIED and both outcomes remain UNKNOWN. Tracking confidence alone does not establish camera-view validity. This component does not detect view changes itself.
- Check selected-arm consistency, confidence of all four selected joints, continuity, sample coverage and unchanged frame geometry. Return and measurements must come from the same capture stream; return records themselves currently carry no arm/session ID.
- Borderline or disagreeing motion signals remain UNKNOWN. Motion uses both shoulder-angle variation and a torso-normalized two-axis elbow-position spread proxy. Large along-torso motion cannot be declared steady solely because perpendicular motion is small. These are projected measurements, not 3D anatomical travel.

The initial development margins are: extension <=150 degrees flags a short return, >=160 has no clear shortfall, and the middle band is unknown. Elbow motion requires shoulder P10–P90 span >=20 degrees AND the combined normalized elbow spread >=0.18. No clear movement requires both <=8 degrees and <=0.10; other combinations are unknown. All selected joint visibility/presence must be >=0.8, with at least 10 samples over 700 ms and no gap above 500 ms. These settings require fresh phone validation before broader claims or tuning.

## Validation and limits

**79 JVM tests passed, zero failures:** previous 63 plus 16 assessment tests. Tests cover independently generated elbow/upper-arm motion, both errors together, uncertainty bands, low confidence, missing/wrong-arm/incomplete data, time gaps, invalid statistics, changed configuration and full development replay through pending-return and measurement components. The old real-phone counter replay remains passing.

The three-clip regression reused 1,292 saved observations, with only the four selected right-arm joints added to the existing compact fixture. No new inference, videos or opposite-arm estimates were generated.

Conditional rule exercise, explicitly ASSUMING a supported view:

| Intended clip | Incomplete-extension flags | Elbow-movement flags |
|---|---:|---:|
| Correct | 0 | 0 |
| Incomplete extension | 7 | 0 |
| Elbow moving | 0 | 8 |

These are not accuracy scores. Default unverified view produces UNKNOWN for every cycle. Applying the saved sampled-review view cautions leaves both judgments unknown for all eight elbow-moving cycles and four range cycles. Even non-caution cycles still assume supported view: sparse visual review did not verify every intervening frame. This demonstrates the uncertainty path and leaves actual camera-view eligibility as mobile-integration/phone-validation work, rather than silently claiming it solved.

Evidence: `curl-form-assessment-test-report.json`, `curl-form-assessment-checkpoint.json`, and the runner log/run manifest referenced by those records. No APK, Android UI or physical-phone test occurred in this checkpoint.

## Exact next bounded task

Connect the completed components into one capture/session pipeline and set summary, preserving arm/session identity and collecting measurements through finalized return timestamps. Make tracking/view eligibility explicit, avoid claiming unsupported form correctness, and address the eighth rep without prematurely judging its return. Add focused integration tests, then build a versioned coaching APK for a short physical-phone trial. Do not repeat completed video extraction, reviews or core implementations. The current installed app remains v0.3 until that APK is built and installed.

The larger goal remains an Android curl coach with tested feedback, followed by a defensible learned-model path. Legacy JSON side ambiguity and feature differences are still unresolved; this rule-based checkpoint does not resolve or conceal them.
