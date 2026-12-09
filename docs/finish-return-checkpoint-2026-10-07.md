# Finish repair checkpoint — 7 October 2026

## Outcome

The final-return gate now uses fresh local stability and the existing movement
detector, rather than also requiring the current angle to remain within three
degrees of an earlier maximum. No numeric counting, form, quality or model
threshold changed. The return peak and timestamp remain the measured endpoint.
The same read-only readiness check supplies live Finish guidance, including
"Last lowering is steady. Tap Finish when done." It does not finish automatically,
certify good form, or guarantee an assessment after the camera becomes stale.
Manual Finish still permits saving an unready set with unknown final assessment.

The ten preserved v0.6 sessions replay with **57 unchanged counted observations
across 3,060 frames**. All previously resolved rep records, form/model outcomes,
frame streams and observation events remain unchanged. With logging enabled or
disabled, the changed core produces identical counts, return boundaries and rules.
Three earlier left-range attempts remain unconfirmed physical counts; the number
57 is a regression total, not verified physical-rep accuracy.

The sole changed v0.6 outcome is rep five in the latest left-elbow recording
`coach_left_1791307819944_45e3e9ca-1aac-4b21-91e6-5d948abb01cb`:
UNKNOWN becomes RESOLVED at explicit Finish. The original frames then produce
rule movement PRESENT and learned movement POSITIVE (feature 38.095451593399055,
logit 4.782634866989289). Extension is NOT_OBSERVED / NEGATIVE. This is newly
assessable existing evidence, not a new phone trial or proof of any direction.
Original v0.6 JSON remains UNKNOWN and has not been rewritten.

The latest right-normal eighth rep remains UNKNOWN: its 4.752-degree recent span
still fails the unchanged three-degree local stability requirement. A real repeat
may benefit from the new guidance; this recording contains no future stable frames
that could justify resolving it offline.

## Checks and intentionally revised older expectations

All **113 direct Kotlin/JUnit tests pass**. Added five tests cover small settled
drift, a still-unconfirmed new bend, read-only readiness and continued lowering,
ten original phone endings, and elapsed-clock freshness at the session boundary.
Existing interrupted/automatic/stale/unfinished/duplicate-timestamp checks remain.

The first run exposed two old expected UNKNOWN outcomes that also satisfy the new
contract, and a synthetic setup that failed to create a counted pending return.
The latter now explicitly asserts its setup and exercises a short stable interval
before direction confirmation. No production threshold was changed for the test.
The two older outcomes were independently audited before changing expectations:

- Earlier phone `elbow_movement`, rep 5: recent EMA span 2.856813 degrees, age 93 ms;
  Finish resolves movement PRESENT. Extension remains UNKNOWN due to wrist quality.
  Existing live correction candidates remain reps 1 and 3; Finish does not speak.
- Development video `AbdulIncompleteRangeCurl.mp4`, rep 8: span 2.285041 degrees,
  age zero. The return resolves at timestamp 41099. Its old input-parity fixture
  stays immutable; a separate Finish-v2 expectation verifies the changed endpoint
  and independently computed features. Recorded view cautions remain enforced.

Independent Python extraction/quality/scoring matches **246 issue outcomes** over
the ten v0.6 sessions, six older development fixtures and four earlier phone
fixtures; maximum logit difference 2.220446049250313e-16. These overlapping
development fixtures are not an independent accuracy sample.

Android assembly, all **113 Gradle JVM tests**, and lint pass (zero errors,
77 existing warnings). APK signature verifies and matches the installed preview.
The packaged model is byte-identical to the frozen bundle; test fixtures are not
packaged. All 149 original source/dataset files and the v0.6 delivery APK remain
unchanged. Results: `curl-finish-build-validation-2026-10-07.json`. The live
camera/UI behavior has not been physically validated in this checkpoint.

Intermediate APK: workspace `work/finish-return-2026-10-07/REP-AI-Curl-Coach-v0.7-candidate.apk`,
62,656,917 bytes, SHA256 `7f66f6e6518031ae63bd31950183a366a050401eb5f2d6892732f0215e4c9b10`.
This has not been requested for installation; v0.6 remains the last delivered APK.

## Files and reproduction

Contract: `finish-return-contract-2026-10-07.md`. Evidence:
`curl-finish-tests-2026-10-07.json`, `curl-finish-replay-validation-2026-10-07.json`.
Changed production files: `CurlPendingReturn.kt`, `CurlCoachSession.kt`,
`ArmCheckCapture.kt`, `ArmCheckActivity.kt`, and app version settings (code 7,
`0.7-curl-finish-check`). Serialized records identify the new return contract with
`return_assessment_version: explicit-finish-local-stability-v2`.

Run `android/tools/export_finish_replay_fixture.py`, then the existing
`android/tools/run_kotlin_checks.ps1 -SkipReplay` (with a checkpoint-specific
ReportPath). Workspace helpers `work/run_finish_replay.ps1`,
`work/ReplayFinishCheckpoint.kt`, and `work/validate_finish_replay.py` compile/replay
the current core and independently validate results. `work/finish-return-2026-10-07`
keeps the original source backup, build-class provenance and replay outputs.
`android/tools/build_coach_preview.ps1 -LogName curl-finish-v07-build-2026-10-07.log`
builds/tests/lints Android using the existing caches.

Source/evidence snapshot: workspace `work/curl-finish-checkpoint-2026-10-07.zip`;
its checksum and verified payload count are in the adjacent `.receipt.json`.
The snapshot contains source, fixtures, audits, before-source backup, replay
outputs, test/build/signature evidence and a SHA256 payload manifest; APK bytes
remain separately at the candidate path above.

## Exact next bounded task

Implement and validate conservative per-issue model/rule agreement for coaching,
including explicit uncertainty, loading-failure behavior, auditable decisions,
consistent live voice/summary use and truthful runtime provenance. Keep the
original trained parameters frozen. Save that checkpoint before a combined phone
rehearsal. No new recording or intermediate APK installation is needed now.

**The trained models remain logging-only in this candidate; spoken corrections
and form summaries still use rules.** Existing v0.6 delivery APK stays unchanged.
Direction coverage, additional participants/devices, real voice timing and the
illustrated mixed-set sequence still need validation; the proposed visual has not
been implemented as an app redesign.
