# Incomplete-extension phone trial — 5 October 2026

Newest session in REP_AI_curl-incompletr range.zip starts at 19:17:08 Pakistan time. The owner reports five incomplete-range reps rather than the requested four; app count is five. Right arm selected, vivo V2438, v0.4. The owner said temporary stationary support had been secured before the test; the app still only has a user-declared side view.

All five reps were assessed and flagged for incomplete extension. No elbow/upper-arm movement error was flagged. No reps remained unknown, including the final rep. This is a successful intended-fault detection result for this one owner-reported phone trial, not a general accuracy claim.

| Rep | Estimated return elbow angle (degrees) | Incomplete extension | Upper-arm movement |
|---|---:|---|---|
| 1 | 137.0 | Flagged | Not observed |
| 2 | 131.1 | Flagged | Not observed |
| 3 | 133.3 | Flagged | Not observed |
| 4 | 122.3 | Flagged | Not observed |
| 5 | 126.4 | Flagged | Not observed |

381 observations over 41.064 seconds; no counting-quality failures, maximum sample gap161 ms. All assessed windows pass the stricter form-quality checks. Independent EMA recomputation matches all endpoints/return angles, and measurement windows match raw same-session frames. The final rep resolved at manual Finish using fresh stable evidence. Numerical gates and source hashes are recorded in the accompanying JSON.

Reps1–4 resolved during recording; rep5 resolved at Finish. The app should show the correction “Lower the weight a little further with control.” Speech is throttled and the final assessment is available in the summary, so there need not be five spoken corrections. The owner now confirms hearing the relevant correction approximately twice. Replaying the delivery timing predicts live cues for reps 1 and 3 with the eight-second repeat limit; the final rep is assessed at Finish. This agrees with the owner report, while the JSON itself remains an assessment record rather than an audio log.

The ten older archive entries are byte-identical to5-10.2.zip. A byte-identical latest-record copy is preserved under Git-ignored ml/data/development/phone-coach for future regression work, not automatically labeled training data. No APK/source/threshold changes were made. Next is testing upper-arm movement separately; final-return handling still warrants attention because of earlier normal sets.
