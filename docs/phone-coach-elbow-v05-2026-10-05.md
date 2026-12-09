# Fresh v0.5 elbow-movement phone trial — 5 October 2026

The newest recording in `REP-Ai-Curl-elbowmovingnow.zip` starts at 20:16:45 Pakistan time. It confirms v0.5-curl-coach-preview on the owner's vivo V2438, Right selected and side view declared. The owner reports hearing voice twice. The archive contains one new session and twelve byte-identical older records.

The app recorded five completed movement cycles, with no interrupted observations or unfinished cycle. Upper-arm movement was flagged on cycles 1–4. Cycle 5 remained UNKNOWN because elbow visibility fell below the stricter 0.8 form threshold on two samples (minimum 0.7894). This is an unassessed rep, not a correct-form verdict. The final return itself resolved successfully at Finish.

| Recorded rep | Upper-arm movement | Minimum elbow visibility | Minimum wrist visibility |
|---|---|---:|---:|
| 1 | Flagged | 0.8784 | 0.6743 |
| 2 | Flagged | 0.8134 | 0.5479 |
| 3 | Flagged | 0.8340 | 0.6160 |
| 4 | Flagged | 0.8720 | 0.6838 |
| 5 | Unassessed | 0.7894 | 0.5804 |

Incomplete extension remained UNKNOWN on all five because wrist visibility failed its stricter form-quality requirement. This trial therefore supports elbow-movement feedback, not an overall form verdict. The separate quality requirements introduced in v0.5 are working in this fresh recording: wrist uncertainty does not erase supported shoulder/elbow/hip evidence.

There are 324 frames over 35.330 seconds; all pass basic counting-quality checks, with maximum interval 181 ms. Independent checks reproduce the smoothed endpoints and returns, match every measurement window to its original frames, and reproduce shoulder angles and torso-relative percentile spreads directly from landmarks. These checks agree with the saved outcomes. No source video was supplied for this session, so five recorded cycles are not independently verified physical cycle boundaries.

The expected correction is “Keep your upper arm steady by your side.” Using frame-receipt times to approximate UI delivery, the eight-second same-message interval permits speech at cycle 1 and cycle 3. Cycle 2 is 6.897 seconds after the first cue; cycle 3 is 12.205 seconds after it; cycle 4 is 5.776 seconds after the second cue. This agrees with the owner's two audible messages. The JSON has no speech-playback telemetry, and the owner did not quote the words in this message.

The final return passes stability checks: recent smoothed range 2.548 degrees, final deviation from peak 1.613 degrees, last frame age 112 ms. Cycle 5 is unknown due to elbow confidence, not an unresolved finish. This does not resolve the earlier final-return usability concerns in other recordings.

Hashes, joint-quality counts, outcomes and verification details are in `phone-coach-elbow-v05-2026-10-05.json`. A byte-identical private record is saved under Git-ignored `ml/data/development/phone-coach`, without automatically treating it as labeled training data. The focused audit can be reproduced with workspace `work/audit_coach_elbow_v05.py`. No APK, application code or thresholds changed; the prior 90-test build remains the delivered version.

Next microstep: five normal right-arm curls on the same stationary side-view setup using v0.5, then export JSON and report any speech. This checks whether the now-enabled elbow assessment produces unnecessary warnings on a fresh normal set. Lower and hold after the last rep before Finish. Earlier normal-set replays already pass; this is a fresh phone check of false warnings after the quality-gate change, not another identical eight-rep counting trial. Custom model training and broader validation remain unfinished.
