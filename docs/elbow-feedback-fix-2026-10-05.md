# Elbow-movement phone failure and v0.5 change

## What happened in v0.4

Newest session in `5 reps elbow moving.zip`: `coach_right_1791211263781_1ac1f01f-3e60-4ad6-b469-2fa963f0536a`, started 5 October at 19:41:03 Pakistan time. Right arm selected, vivo V2438. The owner reports deliberate elbow movement and no voice. The app recorded five completed observations over 36.270 seconds (328 frames) and one interrupted observation.

No correction was generated. Observed cycles 1–4 have UNKNOWN for both errors with `tracking_quality_low`. Cycle 5 has an unresolved final return (`return_not_settled`). Five is below the eight-rep target, so no target announcement was expected either. This explains the silence without needing to assume an audio-volume fault.

The strong quality gate required shoulder, elbow, wrist and hip confidence of at least 0.8 on every sample for both errors. Wrist visibility drops below 0.8 in all four assessed windows, blocking upper-arm feedback even where all joints used by the upper-arm measurement are reliable.

| Observed cycle | Minimum elbow visibility | Minimum wrist visibility | Shoulder/elbow/hip all pass 0.8 throughout? | v0.5 movement result in regression |
|---|---:|---:|---|---|
| 1 | 0.8171 | 0.6176 | Yes | PRESENT |
| 2 | 0.7745 | 0.6073 | No | UNKNOWN |
| 3 | 0.8299 | 0.6982 | Yes | PRESENT |
| 4 | 0.7932 | 0.6470 | No | UNKNOWN |
| 5 | — | — | Final return unresolved | UNKNOWN |

All four windows show large projected upper-arm changes, but that alone is insufficient when the required joints have uncertain measurements. Source hashes, per-joint counts and descriptive movement statistics are in `phone-coach-elbow-movement-2026-10-05.json`. The raw record is preserved byte-for-byte under Git-ignored `ml/data/development/phone-coach`.

## Bounded fix

`CurlFormAssessor` now applies the stricter gate separately to each error. Incomplete extension retains the same selected-arm quality requirements. Upper-arm movement requires strong shoulder, elbow and hip evidence on every sample; it does not use the wrist coordinate in its measurement. All shared checks remain: supported-view declaration, resolved return, valid boundaries, complete measurement window, continuous timestamps, unchanged geometry, usable samples and basic selected-arm tracking. No samples are discarded to make a result pass. No numeric threshold is lowered.

Profile ID changes to `development-margins-v2-per-issue-quality`. Application version increases to `0.5-curl-coach-preview` (code 5). Counting, pending-return logic, speech delivery, and final-return stability rules are unchanged. This is still a rule-based prototype.

## Validation and limits

Two new synthetic tests cover isolated wrist visibility/presence uncertainty, preserved unknown view/return behavior, and a single failing shared joint or basic tracking sample. One end-to-end regression test replays four real phone recordings (1,441 observations): two normal sets, the five incomplete-extension reps, and this elbow-movement set. The expected change is movement corrections for observed cycles 1 and 3 only; remaining uncertain outcomes are preserved. The normal sets retain zero flags, and the incomplete-extension set retains five extension flags and no movement flags.

Final validation PASSED: 90 standard Gradle JVM tests, APK assembly, lint with zero errors (77 existing warnings), and signing/package compatibility with v0.4. Results and hashes are recorded in `curl-mobile-coach-v0.5-validation.json`. The regression outputs match the table above, and normal/incomplete-extension outcomes are unchanged. Physical v0.5 validation remains pending. v0.4 build evidence is archived in workspace `work/curl-coach-v0.4-validation-evidence.zip` before its mutable Gradle reports are replaced.

The elbow recording also contains a suspicious brief projected-angle spike: raw elbow angle rises to 105.6 degrees from 42.4 and falls to 52.1 degrees on the neighboring samples, producing a provisional return near 86.2 degrees and an extra movement fragment before a tracking interruption. Without source video, we cannot establish exact physical cycle correspondence. A total count of five is therefore not proof that all five physical boundaries are correct. The fix does not suppress this concern or claim all five reps were reliably assessed.

This recording guided the fix, so corrected replay is development evidence rather than an independent success rate. A fresh v0.5 phone trial must confirm audible elbow correction. Broader view validation, final-return usability and custom model training remain unfinished.

## Fresh phone follow-up — completed

The subsequent `REP-Ai-Curl-elbowmovingnow.zip` confirms v0.5 on the phone. It contains five completed observations: upper-arm movement flagged on 1–4, unknown on 5 due elbow confidence. There is no tracking interruption and the final return resolves. The owner reports two audible messages, consistent with the correction-repeat policy. Extension remains unknown due wrist confidence. See `phone-coach-elbow-v05-2026-10-05.md` and `.json` for the independent audit. The build-time pending statements above describe the earlier state; a short normal-curl false-warning check is now next.

## Previous next microstep — now completed

Install v0.5 as an update. Then repeat a short elbow-movement test with the same stationary side-view support, capture/export the JSON, and report whether the upper-arm correction was heard. A short simultaneous video would help resolve physical counting boundaries if the angle interruption recurs; it is not necessary to rebuild or re-record the entire dataset.
