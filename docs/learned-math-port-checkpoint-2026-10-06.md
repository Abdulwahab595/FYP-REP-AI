# Learned-model arithmetic port — 6 October 2026

Completed a small Android-source checkpoint to respect the owner's remaining usage allowance. No model refit, APK build or new physical test was performed.

`CurlLearnedMath.kt` implements the learned candidate's two summary features and standardized linear scoring. It consumes an **already smoothed, interpolated normalized-angle sequence**. Return-only elbow P90, shoulder P90-P10, first-minimum tie behavior, missing/invalid evidence, zero-score boundary and parameter direction checks are covered. Null means unassessed. This module is not connected to capture, the set summary or spoken coaching. Models are currently loaded from the parity test fixture only; no production model asset loader was added.

Python exported 2,062 reference cases without fitting: 496 original reps x two stored views x two issues = 1,984 comparisons, plus 39 resolved development cycles x two issues = 78. These are correlated numerical comparisons, not 2,062 independent validation examples. Both features agree within 1e-8 degrees and linear scores within 1e-10; fitted binary decisions agree. Unresolved video cycles remain excluded by the existing evidence pipeline. These fixtures do not test live quality handling.

Fresh compilation of current sources and all ten JVM suites passed **96 tests with zero failures**, including six new learned-math tests and all 90 existing tests. The full reference comparison is one test containing all 2,062 cases. Python's 65-test result remains the previous checkpoint's evidence; those unchanged feature functions were not retested unnecessarily.

Evidence:

- `android/app/src/main/java/com/repai/dataset/armcheck/CurlLearnedMath.kt`
- `android/app/src/test/java/com/repai/dataset/armcheck/CurlLearnedMathTest.kt`
- `android/app/src/test/resources/curl_learned_math_parity.json`
- `ml/tools/export_learned_math_fixtures.py`
- `docs/curl-learned-math-parity-tests-2026-10-06.json`
- `docs/learned-math-port-validation-2026-10-06.json`
- Workspace snapshot: `work/learned-math-port-checkpoint.zip`

Reproduction, only when necessary: run the fixture exporter from `ml`, then from project root run `./android/tools/run_kotlin_checks.ps1 -SkipReplay -ReportPath ./docs/curl-learned-math-parity-tests-2026-10-06.json`. Current source compilation uses existing cached Kotlin/JUnit dependencies. No camera inference is rerun.

**Next exact checkpoint:** implement the Android observation-to-feature adapter, preserving selected-arm identity, causal five-observation history, elapsed-time interpolation to 32 float32 positions, exact resolved-return boundaries and issue-specific quality/view exclusions. Compare raw-observation-to-feature results with the saved Python cases, including missing wrist versus upper-arm eligibility, opposite-arm failures, gaps and unknown returns. Only then add model asset provenance/loading and session logging, define conservative model/rule combination, and build a frozen APK for fresh right/left phone testing. Do not claim full end-to-end Android parity from this arithmetic-only check.

Iteration 2 has already trained the model parameters; Iteration 3 is now transferring and testing them. The installed v0.5 app still uses the existing rule-based coach. Trained mobile feedback and independent validation remain unfinished.
