# Six-normal-curl v0.5 phone check — 5 October 2026

Latest session in `REP_AI_curl_7866.zip`: `coach_right_1791218343448_3bb296ec-2289-4644-b256-fc366566d416`, started 21:39:03 Pakistan time. The owner reports six curls and staying idle briefly after the sixth, in response to the requested normal-curl test. Follow-up confirms no spoken form correction. Right selected; v0.5-curl-coach-preview on vivo V2438, side view declared.

The app recorded six completed cycles, matching the owner's physical count. No incomplete-extension or upper-arm-movement error was flagged. All six extension checks returned NOT_OBSERVED. Five upper-arm checks returned NOT_OBSERVED; cycle 2 is UNKNOWN because its projected elbow spread lies in the conservative uncertainty band. This is not a six-out-of-six overall correct-form verdict.

| Rep | Return angle, degrees | Shoulder P10–P90 span, degrees | Torso-relative elbow spread | Extension | Upper-arm movement |
|---|---:|---:|---:|---|---|
| 1 | 170.87 | 5.18 | 0.0648 | Not observed | Not observed |
| 2 | 176.72 | 7.87 | 0.1074 | Not observed | Unassessed: borderline |
| 3 | 167.16 | 7.05 | 0.0909 | Not observed | Not observed |
| 4 | 170.36 | 5.08 | 0.0915 | Not observed | Not observed |
| 5 | 167.23 | 4.53 | 0.0801 | Not observed | Not observed |
| 6 | 168.33 | 2.49 | 0.0666 | Not observed | Not observed |

Cycle 2 is not a tracking-confidence failure: every selected-joint visibility/presence check passes the stricter 0.8 form requirement. Its elbow spread 0.107397 is above the clear limit 0.10 but below the issue limit 0.18. Shoulder span 7.8666 degrees remains below the clear limit 8 degrees. The assessor therefore preserves uncertainty and generates no correction. Do not tune thresholds just to turn this development observation into a clear result.

Tracking: 289 frames over 40.737 seconds, no basic tracking failures, no interrupted observation and no unfinished cycle. Median frame interval 120 ms; maximum 181 ms. Independent checks reproduce all six smoothed endpoints/returns, exact measurement windows, landmark-derived shoulder angles, torso-relative percentile spreads and required-joint quality outcomes. The thirteen older JSON entries are byte-identical to the previous elbow-trial archive.

The final rep successfully resolves at manual Finish, 9.212 seconds after the sixth count. Final evidence is fresh (139 ms frame age), with recent smoothed range 0.459 degrees and deviation from peak 1.668 degrees, both within the 3-degree stability limits. The hold did not create an extra rep. This successful ending does not remove the earlier end-of-set usability concerns seen in other sessions.

No form correction was expected; the owner confirms none was heard. Six is below the target of eight, so an eight-reached announcement was not expected. JSON stores assessment results, not speech playback telemetry. The physical count is owner-confirmed, while exact boundaries and form are not independently source-video verified.

Evidence: accompanying `phone-coach-normal-v05-2026-10-05.json`, byte-identical private recording under Git-ignored `ml/data/development/phone-coach`, and reproducible workspace script `work/audit_coach_normal_v05.py`. No APK, application code or numerical threshold changed. Existing 90-test build validation remains historical; no new build was needed for this analysis.

The normal-curl false-warning phone checkpoint is complete for this one session. The broader phone evidence now covers a normal attempt, intended incomplete extension and intended elbow movement, with uncertainty retained. This is a single-owner prototype check, not a population accuracy claim or proof of a custom-trained model.

No additional phone recording is needed for the next bounded step: determine a defensible Iteration 2 training subset and compatible live input definition using the already-saved audit. Record what can and cannot be admitted before training. The newly suggested Kaggle source remains supplementary and unapproved pending clip review; it does not resolve the original JSON provenance issues.
