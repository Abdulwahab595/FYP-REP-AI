# Recovered phone evidence and mock-demo checkpoint — 7 October 2026

The current v0.9 frontend is sufficient for the near-term mock demonstration within the supported single-arm, fixed side-view bicep-curl scope. No blocking counting/model/summary inconsistency was found in the four newly recovered complete records. No code, model, thresholds or APK changed. This is a prototype readiness decision, not population validation or a guarantee of every phone/view/error direction.

## Newest elbow screenshot

The supplied screenshot displays Right arm, 00:51, 8/8 counted. Upper-arm steadiness flags **7 reps, with 1 unassessed**. Arm straightening clears **3 checked reps, with 5 unassessed**. The movement-specific next-set recommendation, uncertainty notice and Close/Next set buttons are readable. It does not establish which rep was unassessed, its precise reason, eight physical reps independently of the display, or audible playback. Do not report eight movement flags from the archive filename or label the unassessed reps correct.

Preserved screenshot: workspace `work/phone-ui-v09-2026-10-07/right-elbow-results.png`. Its record is not complete in the supplied ZIP. No additional manual test requested: the user explicitly permits deferring extra verification before the mock presentation.

## Archive and newly recovered records

`8.flagged for elbow movement.zip`: 34,369,097 bytes, SHA256 `24ab8b3c15de90d80f1869d22237499732773a8a950e04861cde34fd4741e914`. The archive lacks an end directory and cuts off during `coach_right_1791368540249_81e0f774-9ee2-4c61-ae99-8a90f5e8c491.json`, whose timestamp corresponds to 15:22:20 PKT. Only 33 complete entries passing CRC/size/JSON checks were used. The incomplete stream was excluded. This establishes a received-file integrity problem; the cause in export/copy/transfer is still unknown.

Four newly available v2 records were byte-preserved under `ml/data/development/phone-coach`. Other cumulative entries must not acquire the ZIP filename's condition label.

| Start time PKT | Version / intended condition | Count | Straightening outcome | Movement outcome | Recorded correction dispatches |
|---|---|---:|---|---|---:|
| 04:48:10 | v0.8 right incomplete | 8 | 8 flagged | 8 clear | 4 lower-further |
| 04:50:32 | v0.8 right elbow moving | 8 | 8 unknown: tracking-quality gate | 8 flagged | 4 upper-arm-steady |
| 10:43:38 | v0.9 right normal | 8 | 8 clear | 8 clear | 0 |
| 10:49:20 | v0.9 right incomplete | 8 | 8 flagged | 7 clear, 1 unknown | 3 lower-further |

Each also dispatched one target-eight announcement. The v0.9 incomplete set's movement rep 1 is unknown because the rule measurement is borderline/inconclusive (`rule_uncertain:movement_borderline_or_disagrees`); this is distinct from the latest elbow screenshot's unexplained unknown. In both v0.8 error records, a later unfinished movement was excluded from the count. Neither is an extra completed repetition.

The two v0.8 condition mappings follow the owner's earlier ordered six-test account and session chronology, not their model predictions. Their physical count of eight is supported by that earlier owner confirmation. The v0.9 normal screenshot matches 00:40 and both eight-clear tallies; its independent physical count was not explicitly stated. The v0.9 incomplete screenshot matches 00:43 and the exact displayed tallies, and the owner explicitly confirmed eight physical reps and hearing the lower-the-weight correction. Queued speech logs alone do not prove playback.

## Validation

- Full saved-record replay matches all four records, excluding actual UI speech dispatches, which are checked separately: **32 reps / 1,595 frames**.
- Independent Python feature/quality/model calculations reproduce **64 issue outcomes**, maximum logit difference **0**. Final states match the model/rule agreement truth table.
- All **15** actual cue sequences match the replay candidates, with dispatch delays 123–218 ms. Form-cue freshness, cooldown and final assessed-rep eligibility pass.
- Result projection reproduces saved final assessments. Missing-model replay preserves counts and abstains on form.
- All 31 frozen core source hashes match the validated v0.8 runtime. The result-review runtime source manifest also matches. Model asset and delivered v0.9 APK hashes are unchanged.
- No fresh Android build/test run was needed because this checkpoint changes evidence/docs only. Existing v0.9 build/lint and 136-test results remain the relevant implementation checks.

The earlier audit plus these recovered v0.8 right-error records now cover all six intended v0.8 conditions. All six counts match the owner's eight-rep report. This does **not** mean every intended error was flagged: the intended left-range final rep continued lowering and was cleared; some other issue checks were unknown. The original five-record audit remains immutable historical evidence; this report supplements it.

Machine evidence: `phone-v09-recovered-audit-2026-10-07.json`. Workspace intake/replays/reviews: `work/phone-v09-final-2026-10-07`. Reproduction helper: `work/validate_latest_v09.py` uses the frozen source-verified JVM runtime; no fitting on phone tests.

## Next checkpoint

Keep the current installed v0.9 for the mock demo. Defer extra manual checks unless a real blocker appears. Later investigate cumulative ZIP truncation and obtain the already-saved newest elbow record rather than requesting repeat exercise just to repair a transfer.

The previous presentation is context for a later **slide-by-slide text replacement guide**, preserving the original design. Do not generate a new deck. The 23-slide text/notes inventory and implementation-claim corrections are preserved separately. No extra frontend redesign or repeated training is necessary merely to prepare the mock presentation.
