# Recovered left-arm elbow trial — 6 October 2026

**The recovered record contains five counted reps. Both trained and rule movement checks flag reps 1–4; rep 5 remains unassessed because its final return fails the existing Finish gate.** Extension is negative/not observed on reps 1–4 and unassessed/unknown on rep 5. Do not describe this as five detected movement errors.

## Truncated archive and verified recovery

Source: `C:\Users\abdul\Downloads\REP_AI_Curl_left_bicept.zip`, 20,686,791 bytes, SHA256 `dccdbf534d75f51ef17b63c4fb6316ea67e3f7036aee9559aa7fefa826af930c`. It begins with ZIP local entries but has no closing central-directory/end marker; normal ZIP opening fails. Size was stable across reads. The file is incomplete, not a fully verified original archive. The cause (export versus transfer) is unknown.

A bounded read-only recovery verified DEFLATE completion, compressed/uncompressed sizes, CRC32 and JSON parsing for **22 complete entries**. Of these, **21 older entries are byte-identical** to the previous valid `REP_AI_curl_sets_Left.zip`; one is new. Recovery stops inside the older right-arm incomplete-range record `coach_right_1791288367037_f5ce364a-eb35-4101-9122-4bc620f7e9af.json`. That partial record is excluded, and the later old right-elbow record is absent. Both remain intact in prior evidence.

The new left record is fully recovered and independently verified: `coach_left_1791307819944_45e3e9ca-1aac-4b21-91e6-5d948abb01cb.json`, 2,531,495 bytes, SHA256 `89bc2161792efd466f0fe7ddb65e7983bb4bd44b31ab696548df2eb9e1d8e360`. It begins at **22:30:19 Pakistan time**, v0.6, vivo V2438, left selected, rear camera, declared side view.

The app exports JSONs sorted by filename (`ArmCheckActivity.savedFiles`), consistent with the recovered sequence: complete left entries precede the truncated older right entries. This supports identifying the new left record despite the damaged archive tail. It does not establish global completeness of the original file. No re-export is needed to analyze this intact record.

Recovery tool/evidence: workspace `work/recover_left_elbow_zip.py`, `work/phone-left-elbow-v06-recovery/recovery.json`, and `complete-records-only.zip`. The recovered ZIP passes integrity checks; it is a derived archive and must not be substituted for the original's integrity status.

## Recorded assessments

| Rep | Trained movement | Rule movement | Trained extension | Rule extension |
|---|---|---|---|---|
| 1 | Positive | Present | Negative | Not observed |
| 2 | Positive | Present | Negative | Not observed |
| 3 | Positive | Present | Negative | Not observed |
| 4 | Positive | Present | Negative | Not observed |
| 5 | Unassessed | Unknown | Unassessed | Unknown |

The model bundle and training provenance match the frozen Iteration 2-trained models, SHA256 `a7f25ab79bae3f040440043f7145e5b131f18aae21c0ba2fa97be8975435630e`, with no load issue. All 269 frames over 29.283 seconds pass basic counting quality; median gap 100 ms, maximum 201 ms. All eight issue inputs for resolved reps pass their quality screens.

Reps 1–4 have pixel-geometry shoulder spans of 33.51–38.58 degrees and torso-relative elbow spread 0.364–0.400, exceeding both movement-rule margins. Return angles are 168.54–173.14 degrees, with no extension shortfall flagged. The fifth rep has null learned feature/score, not a forced positive/negative prediction.

## Why rep five remains unassessed

The observer counts five completed cycles with no extra incomplete cycle. Finish occurs 4.277 seconds after count five, with a fresh frame 121 ms old. The recent smoothed elbow span is only **0.768 degrees**, within the 3-degree stability tolerance. However, the final estimate of **167.58 degrees** is **4.712 degrees below the pending return peak of 172.29 degrees**, exceeding the separate 3-degree peak-to-final allowance. The latter rejects finalization as `UNKNOWN / return_not_settled`.

Thus the final rep is counted but neither issue is assessed. This is a repeated Finish usability limitation under the current contract; it is not a model-loading failure, ZIP corruption of this record, or a negative movement prediction. Do not loosen a threshold merely to clear this example. A future change needs an explicit final-return contract and regression coverage for continued lowering, unfinished reps, stale/lost tracking, and normal end-of-set motion.

The owner was asked to confirm physical count, intended elbow movement, cue heard, and any motion during Finish. Until answered, five is the recorded count, not independently confirmed physical ground truth. Expected rule cue is **“Keep your upper arm steady by your side.”** Nominal received-frame timing permits reminders after reps **1 and 3**; actual playback is not logged. Rep five emits no form cue.

## Independent verification and next work

Explicit LEFT-joint/angle extraction reproduces all eight numeric learned features/scores exactly; both fifth-rep issue results are appropriately unassessed. Landmark angles, smoothing, resolved windows, rule statistics and both Finish criteria independently agree. Full JVM replay reproduces every serialized phone field within tolerance 1e-8. Disabling learned logging preserves counts, return decisions and rule assessments. CRC validation and replay are separate checks: neither establishes physical exercise truth or overall accuracy.

No app, APK, model, parameter or training change. Models still run in experimental logging only, with voice and summaries rule-based. Existing normal, incomplete-extension and elbow-movement trials now include both arm selections, but remain same-owner/device prototype evidence with known unassessed cases. Old saved-left training channels remain physically ambiguous.

Machine-readable evidence: adjacent `phone-coach-left-elbow-v06-2026-10-06.json`; private target copy under `ml/data/development/phone-coach`; workspace `work/audit_coach_left_elbow_v06.py`, existing `work/ReplayFreshCurlV06.kt`, and `work/phone-left-elbow-v06-replay`.

Next bounded development checkpoint: consolidate the frozen evidence and define a conservative policy for when trained predictions may affect feedback; address the repeated Finish interaction before requesting another APK trial. Preserve abstentions and count/assessment separation, do not retrain on these test sets, and add only regression cases justified by the actual changes. No duplicate recording request is needed merely to make this set pass.
