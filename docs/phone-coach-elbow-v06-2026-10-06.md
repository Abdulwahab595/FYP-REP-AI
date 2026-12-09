# Fresh v0.6 elbow-movement phone audit — 6 October 2026

**Five physical elbow-moving curls confirmed by the owner; five counted. Both the Iteration 2-trained movement model and the current coaching rules flag upper-arm movement on all five.** The owner reports hearing the voice two or three times.

## Source and provenance

`C:\Users\abdul\Downloads\elbow moving.zip` has eighteen JSON entries: seventeen unchanged from `incomplete range.zip` and one new recording. ZIP integrity passes. Archive SHA256: `40d54738859bb3d167bdc74005252818e82af7f17d186d1995a12b5ba818b263`.

New record: `coach_right_1791289674207_8824feba-2cb8-4e27-8360-25fdc9baa498.json`, SHA256 `7d86d9cb584e5007f0969e2bbfbd608204549432e49fd1deed1e069c201ce6c9`. Recorded **17:27:54 Pakistan time**, v0.6, vivo V2438, right selected, rear camera, user-declared side view.

The frozen `iteration2-issue-models-v1` bundle and its Iteration 2 training provenance match, with no load issue. Bundle SHA256: `a7f25ab79bae3f040440043f7145e5b131f18aae21c0ba2fa97be8975435630e`. This is a fresh post-freeze record, not used for fitting or parameter selection. Models remain experimental logging only; voice and ordinary summaries still use the existing rules.

## Per-issue results

| Rep | Trained movement check | Rule movement check | Trained straightening check | Rule straightening check | Minimum wrist visibility |
|---|---|---|---|---|---:|
| 1 | Positive | Present | Unassessed | Unknown | 0.652 |
| 2 | Positive | Present | Unassessed | Unknown | 0.674 |
| 3 | Positive | Present | Unassessed | Unknown | 0.757 |
| 4 | Positive | Present | Negative | Not observed | 0.878 |
| 5 | Positive | Present | Negative | Not observed | 0.884 |

All five movement windows pass their shoulder/elbow/hip quality checks. Wrist visibility falls below the stricter 0.8 form threshold on reps 1–3, so straightening remains unknown. Their forced audit-only numeric extension scores are negative, but **must not be counted as three assessed negatives**. This exclusion does not invalidate the independently eligible movement check.

Pixel-geometry shoulder robust spans are 36.06–46.14 degrees, and torso-relative elbow spreads are 0.495–0.554. Both movement measures exceed the existing rule issue margins. All 269 raw frames over 29.696 seconds pass basic counting quality; median gap 100 ms, maximum 184 ms.

## Ending and voice

All five completed returns resolve before Finish. After count five, the measured elbow angle falls from approximately 175.88 to 165.83 degrees. This renewed flexion finalizes the fifth return and opens an additional unfinished observation. Finish retains **five completed counts**, with the extra observation marked `INCOMPLETE / stopped_before_endpoint`; it does not manufacture a sixth rep.

The owner did not explicitly answer whether the arm was moved again after the fifth rep. The measurements alone cannot determine physical intent or distinguish body/camera movement from pose-estimation changes. This is not evidence of a successful stable-Finish interaction; earlier final-return usability concerns remain open.

Expected cue: **“Keep your upper arm steady by your side.”** Using received-frame times to approximate UI delivery, the eight-second repeat rule allows cues for reps 1, 3 and 5, consistent with the reported two or three messages. Exact playback/full wording is not logged. No eight-reached announcement is expected.

## Verification and next step

Independent raw-input extraction matches all ten learned features and scores exactly, including three quality-excluded extension decisions. Landmark angles, smoothed returns, measurement windows and movement statistics agree. Complete JVM replay reproduces every serialized field within numeric tolerance 1e-8. Disabling learned logging preserves all five counts, return boundaries, rule assessments and the incomplete final event. No source, model, training or APK change.

This supports detection of the intended elbow-movement error in this one same-owner/device trial. It does not establish general accuracy or left-arm performance. The other tested error's uncertain results remain explicitly excluded.

Detailed evidence: adjacent `phone-coach-elbow-v06-2026-10-06.json`; private raw copy under `ml/data/development/phone-coach`; reproducible workspace `work/audit_coach_elbow_v06.py`, existing `work/ReplayFreshCurlV06.kt`, and `work/phone-elbow-v06-replay` outputs.

Next small step: **five normal left-arm curls**, selecting Left arm and placing the left side nearest the stationary camera. Briefly hold the lowered arm and remain in view at Finish. Ask for physical count and any form correction heard. Then test left-arm error cases separately before defining/finalizing a conservative learned-feedback policy. Do not assume that old saved-left channels establish physical left-arm validation.
