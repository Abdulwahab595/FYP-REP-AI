# v0.8 — experimental trained-model and rule agreement coaching

Built 7 October 2026. Frozen Iteration 2 models now participate in final form
decisions consumed by live text, spoken requests and summaries. v0.6 only logged
predictions; v0.7 was an intermediate Finish-only candidate. No training, weight or
numeric threshold change occurred. The Finish-v2 repair/readiness is included.

## Contract and integration

`CurlCoachingPolicy.kt` implements the predeclared nine-case per-issue contract:
rule PRESENT plus model POSITIVE flags an issue; rule NOT_OBSERVED plus model
NEGATIVE reports it not observed. Disagreement or either uncertain input is UNKNOWN.
Setup, return, session/arm/cycle/model identity, finite evidence and quality are
checked. Issues remain independent. Missing models disable form coaching with an
explicit message; counting continues. No silent rule-only voice fallback exists.

Capture explicitly selects `MODEL_RULE_AGREEMENT`; default legacy mode remains for
regression tools. New `curl-coach-v2` records preserve final `assessment`, raw
`rule_assessment`, and `learned` features/scores/uncertainty. Runtime policy is
`per-issue-model-rule-agreement-v1`; model mode is
`experimental_model_rule_agreement` and `controls_spoken_feedback` is true for
confirmed-side-view coaching with a loaded model (false for count-only).
The byte-identical research asset retains its original export metadata
(`experimental_logging_only`, `deployable: false`). Runtime promotion is recorded
by the application policy; it does not imply population validation of the artifact.

`CurlSpeechPolicy.kt` centralizes tested timing: one newly finalized rep, six-second
freshness, eight-second same-message gap, target-eight priority, no form cue at/after
target or during poor tracking. Backward rep IDs and another session are rejected.
Finish-only assessments affect the summary without an extra spoken form cue.
Live UI and summary both consume final `assessment`, never raw `rule_assessment`.

`speech_attempts` captures dispatch requests/results, including queued, rejected,
muted or unavailable. It does not establish playback or hearing. Wrong-session
and mismatched form text are rejected. Attempts after closure are not added.
Offline cue candidates are separate and never represented as real dispatches.

## Validation

All **124 direct Kotlin/JUnit tests and 124 Gradle JVM tests pass**. Eleven new
tests cover the matrix, model veto, exclusions, six development-session integrations,
missing models/count-only, dispatch audit and timing. Android build/lint pass:
zero errors, 77 existing warnings. Signature matches v0.6. APK contains the policy
marker and exact frozen model bytes; training/replay fixtures are not packaged.

Ten preserved v0.6 sessions replay in legacy, agreement and missing-model modes:
**57 unchanged recorded counts / 3,060 frames**, returns, measurements, raw rules
and model features/scores. Independent truth-table checks cover 114 issue outcomes.
Here, rules and models already agree wherever both are definite, so no final states
change: extension 25 flagged / 28 not observed / 4 unknown; movement 10 / 45 / 2.
This is retained behavior, not measured accuracy improvement. Model disagreement
veto is established by unit tests. Missing models leave all form outcomes unknown.
Three earlier attempts still lack confirmed physical counts.

All 149 original source/dataset files, previous APKs/Finish snapshot and frozen
model bytes remain unchanged. These are same-owner development checks. New APK
camera/UI timing, speech, both-arm errors and the mixed-set demo need phone testing.
No new-person or all-direction detection claim is warranted.

## Delivery and resume

APK: parent outputs `REP-AI-Curl-Coach-v0.8.apk`, 62,661,017 bytes, SHA256
`b3d6503841cf9cf9fc11fa7421f82a45e89cc0cfb76bba0cb2bcaa82131ade1c`.
Code 8 / `0.8-curl-agreement-coach`, package `com.repai.dataset.armcheck`.
Install over the existing app; do not uninstall or clear recordings.

First phone check: eight normal right-arm curls on fixed support with confirmed
side view and audible media volume. Hold comfortably lowered/still briefly after
rep eight, follow Finish guidance, save/export ZIP. Note physical count and any
form speech; the eight-target message is not a correction. Audit the new v2 record,
model/rule/final decisions, dispatch attempts and Finish. Then staged error/left/
mixed-set checks; do not request every recording at once or retrain.

Evidence: `curl-agreement-tests-2026-10-07.json`,
`curl-agreement-replay-validation-2026-10-07.json`,
`curl-agreement-build-validation-2026-10-07.json`; predeclared
`agreement-coaching-contract-2026-10-07.md`. Workspace helpers:
`ReplayAgreementCheckpoint.kt`, `run_agreement_replay.ps1`,
`validate_agreement_replay.py`, `validate_agreement_build.py`. Build command:
`android/tools/build_coach_preview.ps1 -LogName curl-agreement-v08-build-2026-10-07.log`.
Verified source/evidence snapshot: workspace `work/curl-agreement-checkpoint-2026-10-07.zip`
with checksum/payload count in adjacent `.receipt.json`; APK stored separately.
