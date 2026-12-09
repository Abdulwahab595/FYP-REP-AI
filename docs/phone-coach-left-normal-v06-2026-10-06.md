# Fresh v0.6 normal left-arm trial — 6 October 2026

**Five reps counted; both trained issue models NEGATIVE on all five; both rule checks NOT_OBSERVED on all five. No unassessed rep or form-correction candidate.** This is the first fresh physical left-selected normal recording audited with the deployed v0.6 trained models.

Owner response: “no i don't think so.After 5 reps i didnot performed any rep further but bending movement i donot remember”. Record five physical reps and no additional curl. The initial “no I don't think so” is tentatively interpreted as no remembered correction in response to the combined question, not definite proof of silence. Normal left-arm form is the requested test intent, not independently verified video truth.

## Source and model

`C:\Users\abdul\Downloads\Left_Curl_Bicept.zip`: nineteen entries, eighteen byte-identical to `elbow moving.zip`, one new record; ZIP integrity passes. Archive SHA256 `04a9183c2a2d96cf6a227ef18fbd3453aebd97ebc34b2a6326b2ba98051b9567`.

New record `coach_left_1791305766587_8e7c1aa6-e803-470e-b65e-fd749c0f120d.json`, SHA256 `e971283532fadd3b378b2ef2cbb7fc5ea77727e42e0046149a2aceef1d173c51`; **21:56:06 Pakistan time**, vivo V2438, v0.6, left arm, rear camera, declared side view.

The frozen Iteration 2 model bundle matches SHA256 `a7f25ab79bae3f040440043f7145e5b131f18aae21c0ba2fa97be8975435630e`, with no load error and matching source/config provenance. It was trained from the union of 400 original reps/50 sessions. The new record was collected after freezing the model and was not used for fitting or parameter selection.

## Results and selected-side checks

| Rep | Returned elbow angle (pixel geometry) | Trained extension | Trained movement | Both rule checks |
|---|---:|---|---|---|
| 1 | 168.76° | Negative | Negative | Not observed |
| 2 | 169.30° | Negative | Negative | Not observed |
| 3 | 174.65° | Negative | Negative | Not observed |
| 4 | 170.38° | Negative | Negative | Not observed |
| 5 | 172.71° | Negative | Negative | Not observed |

All ten trained issue windows pass confidence, visibility, geometry and timing checks. All 303 frames over 32.628 seconds pass basic counting quality; median sample gap 100 ms, maximum 151 ms. Minimum selected-joint visibility across resolved measurement windows is approximately 0.828. Rule shoulder spans are 2.660–4.196 degrees, with torso-relative elbow spread 0.0514–0.0903, within existing clear margins.

Independent auditing explicitly uses **left shoulder 11, elbow 13, wrist 15 and hip 23**, left elbow/shoulder angle fields, and LEFT measurements. Selected physical-side/session/cycle identity matches through each saved result. No opposite-arm substitution, mirroring or fabricated joint data was used.

## Ending and audio

The fifth count occurred before an approximately 7.92-degree measured renewed bend (172.71-degree peak to 164.79-degree minimum). That motion finalizes rep five and opens an additional INCOMPLETE observation, `stopped_before_endpoint`, retained at Finish without becoming a sixth count. The owner confirms no further curl and cannot remember the bend. The trace alone cannot establish the physical cause; this is not proof of a stable-Finish success. Earlier Finish usability issues remain open.

No form-correction candidate is produced, and no eight-reached announcement is expected in a five-rep set. Playback telemetry is absent, so do not strengthen the owner's tentative recollection into confirmed audio silence.

## Verification and next step

Independent raw-observation extraction reproduces all ten learned features/scores exactly. Recomputed left landmark angles, smoothing, measurement windows and rule statistics agree. Full JVM replay matches every serialized record field within numeric tolerance 1e-8; replay without learned logging preserves all five counts, returns, rule assessments and the incomplete tail event.

No app, APK, model, parameter or training change. **Learned outputs remain experimental logging; spoken corrections and ordinary summaries remain rule-based.** This one same-owner/device normal trial supports correct selected-left input handling and lack of targeted-error flags here. It does not establish left-arm error sensitivity, overall form correctness or general accuracy. Old saved-left training channels remain physically ambiguous.

Full evidence: adjacent `phone-coach-left-normal-v06-2026-10-06.json`; private raw copy under `ml/data/development/phone-coach`; workspace `work/audit_coach_left_normal_v06.py`, existing `work/ReplayFreshCurlV06.kt`, and `work/phone-left-normal-v06-replay`.

Next small step: **five incomplete-extension left-arm curls**, same v0.6 and stationary side view, Left arm selected, left side nearest camera. Curl up normally and stop lowering before full straightening; keep the upper arm steady. Briefly hold the same partly lowered endpoint after rep five, stay in view for Finish, export and report any correction. Test left-arm elbow movement separately afterward before deciding the conservative learned-feedback policy.
