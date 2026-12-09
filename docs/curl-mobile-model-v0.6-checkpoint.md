# REP-AI Curl v0.6 — trained models integrated for phone validation

Built on 6 October 2026. This update includes the two frozen classifiers trained from Iteration 2 JSON and runs them after a return is finalized. Their features, scores, uncertainty reasons, selected arm, session/cycle identity and model provenance are saved with each recording. **Spoken corrections and the existing set-summary form counts still use the v0.5 rule-based coach.** The learned outputs are experimental logging, not promoted coaching decisions. About and the saved summary explain this distinction.

## What changed

- Ported raw normalized-angle preprocessing: selected channel only, causal five-observation mean with pre-window history, exact resolved endpoints, elapsed-time interpolation to 32 float32 positions, and the previously verified issue-summary/scoring functions.
- Retained separate strong evidence checks: shoulder/elbow/wrist for extension; shoulder/elbow/hip for movement. Missing/invalid inputs, observation gaps, out-of-frame joints, unresolved returns, recorded view cautions and unconfirmed side view leave learned decisions unassessed. Forced numeric predictions are separately named for audit; they never override those decisions.
- Packaged the exact frozen model bytes and verified their digest before loading. Each recording records the model ID, source/config fingerprints, training counts and `controls_spoken_feedback: false`. The bundle retains the original `deployable: false` metadata. There was no model refit, threshold change, or promotion.
- Connected capture to the learned models once at startup and connected finalized reps to evaluation. A missing/invalid model asset leaves the established coach available and records the load failure; the summary says the additional checks were unavailable.
- Version code 6 / `0.6-curl-model-check`, package `com.repai.dataset.armcheck`. Original update signing identity is preserved.

The two heads use 272 and 280 training reps respectively, sharing 152 correct reps: their union is 400 original curl reps across 50 sessions. Two saved channel views per rep remain correlated weak supervision. Actual working arms in the old dataset remain unresolved. This has not become general accuracy evidence merely because the models now run in Android source.

## Validation

All **108 Gradle JVM tests pass**, including the prior 90, six learned-math tests, seven input-adapter tests and five model/session integration tests. APK assembly and lint pass; lint reports 0 errors and 77 existing warnings. An initial test compilation failed on Kotlin nullable-property smart casts across module boundaries; local checked references fixed the test source, and the full Gradle check then passed.

- 2,062 preprocessed-sequence comparisons verify Kotlin/Python features, scores and binary decisions.
- 80 raw-observation/issue comparisons cover all 40 cycle outcomes from the six existing recordings, including an unresolved ending and view/quality exclusions.
- Session replay checks all 40 outcomes with and without learned logging, preserving counts, returns and coaching assessments. It verifies serialization, asset identity, count-only behavior, absent-model fallback, idempotent finish and synthetic left-side routing. Synthetic routing does not validate real left-arm performance.
- The packaged model JSON is byte-identical to the frozen export. Test fixtures and training recordings are not packaged in the APK.
- Original source/data preservation, model hashes, test/lint reports, build log, APK digest and signer identity are saved in `curl-mobile-model-v0.6-validation.json`. The signature matches the existing preview. The old v0.5 delivery APK remains unchanged.

These are offline build/replay checks. Physical Android timing, asset startup, capture-to-logged-output operation and newly recorded form performance still require the fresh phone test. Earlier right-arm development examples informed feature design and must not be described as fresh accuracy validation. The old saved-left movement labels remain a weakness; a fresh physical left-arm test is still required.

## Delivery and resume point

APK: parent outputs folder `REP-AI-Curl-Coach-v0.6.apk`. Source: this project; the learned files are in `android/app/src/main/java/com/repai/dataset/armcheck/`, and the model bundle is `android/app/src/main/assets/curl_issue_models_v1.json`.

First manual step: install v0.6 over the existing app. Make **one set of six normal right-arm curls**, using stationary support, the confirmed side view and the working arm nearest the camera. After rep six, hold the comfortably lowered position briefly and have Finish pressed while still in view. Export the recordings ZIP; note any spoken form correction. This checks the new on-phone model recording path and unwanted predictions without mixing intended errors into the first trial.

Next audit: identify the new v0.6 record, verify the model asset/config/source hashes and raw-observation replay against Python, check counts/quality/learned outputs against the owner's report, and ensure existing spoken coaching is preserved. Then request short incomplete-extension, elbow-motion and left-arm tests in separate steps. Freeze a conservative rule/model agreement policy only after this evidence is available; do not enable learned voice merely to make the model appear influential. Do not claim the trained model already controls coaching.

No new large training collection, video extraction, Kaggle download or broad model search was performed. The fixed learned candidate and the earlier failed experiments remain preserved. Build reproduction: `android/tools/build_coach_preview.ps1`; exports: `ml/tools/export_learned_observation_fixtures.py` and `ml/tools/export_android_issue_models.py`. Do not rerun completed training when resuming.
