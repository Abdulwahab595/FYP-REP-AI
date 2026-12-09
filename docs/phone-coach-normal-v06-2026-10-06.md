# Fresh v0.6 normal-curl phone audit — 6 October 2026

The latest recording contains **eight counted reps**, matching the owner's report of eight physical curls. The owner reports hearing the eight-reps-reached/completed and press-Finish announcement. No form correction was reported. This is a normal-attempt test by context, not independently video-verified form ground truth.

## Two new recordings, fourteen unchanged older records

Archive: `C:\Users\abdul\Downloads\REP_AI_curl_correct.zip`.
SHA256: `0973d036260a1c9d203eed2f4eed3b692ae19d8802e877d2536046ac9ca2ed73`.
All fourteen older JSON entries are byte-identical to `REP_AI_curl_7866.zip`; archive integrity passes. Both new records use v0.6, right arm, user-declared side view, rear camera, vivo V2438. The earlier recording's physical count was not separately confirmed.

| Recording (Pakistan time) | Counted | Learned extension check | Learned upper-arm check | Existing rule checks |
|---|---:|---|---|---|
| 12:44:38 | 8 | 8 negative | 8 negative | Extension: 8 not observed. Movement: 7 not observed, rep 3 unknown. |
| **Latest, 12:46:09** | **8** | **7 negative, rep 8 unassessed** | **7 negative, rep 8 unassessed** | Both issues: 7 not observed, rep 8 unknown. |

Negative means that particular model did not flag its target error. It is not an overall correct-form verdict. All assessed learned windows pass their required-joint confidence, visibility, geometry and timing checks. All 983 raw frames pass basic selected-arm counting quality (499 earlier, 484 latest).

## Why the latest eighth rep remains unassessed

The observer counted rep eight normally. Finish occurred 7.301 seconds after that count, with a fresh frame only 101 ms old. The final 400 ms of smoothed elbow measurements span 4.752 degrees, and the final measurement is 5.632 degrees below the pending return peak. Both exceed the existing 3-degree stability allowance. Thus the return remains `UNKNOWN / return_not_settled`; both learned inputs are `UNASSESSED / unresolved_return`, with no fabricated numeric score.

This is a limitation of the current Finish interaction. It is not a lost count, model-loading failure, or a detected form error. The measurements alone cannot establish whether the physical arm, body, camera, or pose estimate caused the change. Keep final-return usability open; do not loosen thresholds just to clear this case.

The earlier recording finished 1.905 seconds after count eight, with a 0.271-degree recent span and 1.027-degree peak-to-final difference, so its eighth return resolved. Its rule-based movement check was uncertain on rep three (shoulder span 8.649 degrees; torso-relative elbow spread 0.105245), while the trained movement model was negative. Preserve this difference rather than describing every rule check as clear.

## Trained models and independent verification

Both records contain the exact pinned bundle `iteration2-issue-models-v1`, SHA256 `a7f25ab79bae3f040440043f7145e5b131f18aae21c0ba2fa97be8975435630e`, with no load issue. Its parameters were fitted from Iteration 2 JSONs: union 400 original reps across 50 sessions. Both old channel views remain weak, correlated training evidence; old physical-arm ambiguity is not resolved by this trial.

The models execute on the phone in `experimental_logging_only` mode. **Spoken corrections and the ordinary form summary still use the existing rules.** Neither model controls speech yet.

Independent Python extraction from all raw observations, using the frozen research implementation and parameters, matches all 32 issue outcomes: 30 numeric features/scores and two appropriately unassessed outcomes. Maximum absolute feature difference is 1.78e-15; maximum score difference is 2.23e-16. Selected-arm normalized and pixel angles were independently recomputed from landmarks, and resolved measurement windows, EMA return angles, rule statistics and Finish gates were verified.

Full JVM replays through the current mobile core reproduce both phone records, comparing every serialized field with numeric tolerance 1e-8. Replaying both again without learned logging preserves all 16 counts, return boundaries and rule assessments. These are replay checks of two recordings, not additional independent physical trials.

No retraining, model selection, parameter changes, app changes or APK rebuild occurred. These recordings were collected after the model freeze and were not used to fit it. They are still same-participant, same-device evidence and do not establish population accuracy, left-arm reliability or faulty-form sensitivity.

## Saved evidence and next small step

Machine-readable report: `phone-coach-normal-v06-2026-10-06.json` beside this file. Private byte-identical new records are under `ml/data/development/phone-coach`. Reproducible helpers are workspace `work/audit_coach_normal_v06.py` and `work/ReplayFreshCurlV06.kt`; replay files and runtime details are in `work/phone-normal-v06-replay`.

Next: on the same installed v0.6 and stationary side view, record **five right-arm curls with deliberately incomplete lowering**, keeping the upper arm steady. After the fifth, briefly hold that same intended lowered endpoint without adding a full straightening, stay in view and have a helper press Finish if available. Export the ZIP and report any correction heard. This checks fresh incomplete-extension sensitivity; elbow-movement and left-arm trials remain separate later steps. Final-return interaction improvement remains a separate implementation item.
