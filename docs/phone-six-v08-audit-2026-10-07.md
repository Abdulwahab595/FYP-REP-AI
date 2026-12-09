# First v0.8 phone trials — 7 October 2026

Four of the six intended conditions are available as intact records. All five recovered new recordings, including one extra attempt, match the owner's confirmed physical counts. Models trained on Iteration 2 data participated in final form coaching on the phone. This is promising same-owner/device evidence, not completion of the six-condition check or a population accuracy result.

## Input integrity and provenance

Downloads contains six named v8 exports. `v8-rightarm-correct reps.zip` is a valid ZIP. The other five lack their end directory and terminate inside a compressed JSON entry. Bounded read-only recovery accepted only complete deflate streams with matching size, CRC and parseable JSON; partial entries were excluded. Cumulative entries were deduplicated by session ID and exact SHA256. All matching previously saved files are byte-identical.

The union contains 29 complete unique sessions, including **five v0.8 recordings**. New right-incomplete and right-elbow recordings are absent from all complete entries. Do not substitute old v0.6 records or infer success from the export filenames. A new cumulative export should recover them without another exercise recording; actual continued availability on the phone remains to be checked.

Archive sizes, SHA256, per-member CRC/SHA256, recovery stop offsets and source membership are in `work/phone-six-v08-2026-10-07/inventory.json` at the workspace root. Original ZIPs remain untouched. Cause of truncation is unknown; these files do not establish whether export, copying or download was interrupted.

## Results and owner confirmation

Owner confirms eight physical reps per intended set, no normal-set form corrections, and clarifies the earlier left incomplete-range attempt intentionally contained nine reps. Both intermediate left attempts were incomplete-range tests; the later eight-rep attempt is the intended test. Times below are Pakistan time.

| Recording | Count / owner count | Straightening: flagged / clear / unknown | Movement: flagged / clear / unknown | Form dispatches |
|---|---:|---|---|---:|
| Right normal, 04:44:59 | 8 / 8 | 0 / 7 / 1 | 0 / 8 / 0 | 0 |
| Left normal, 04:52:27 | 8 / 8 | 0 / 8 / 0 | 0 / 7 / 1 | 0 |
| Left incomplete, earlier 04:54:15 | 9 / 9 | 8 / 0 / 1 | 0 / 9 / 0 | 3 lower-further |
| Left incomplete, intended 04:55:22 | 8 / 8 | 7 / 1 / 0 | 0 / 8 / 0 | 3 lower-further |
| Left elbow moving, 04:57:33 | 8 / 8 | 0 / 6 / 2 | 8 / 0 / 0 | 4 upper-arm-steady |

“Clear” here means this specific error was NOT_OBSERVED in an assessable window, not certification of full correct form. Each recording also has one target-eight announcement. All 15 speech dispatches returned TTS success; the owner reports hearing the respective voices overall. Dispatch success does not prove complete playback or exact heard count.

Right-normal straightening rep 3 is borderline. Left-normal movement rep 1 is borderline. Neither produces a correction. Left-elbow straightening reps 2 and 8 are unknown due to tracking quality for that issue; movement remains assessable and flagged on all eight. This demonstrates why assessed/unknown must remain visible in the eventual set summary.

The intended left incomplete set's eighth rep first reaches a stable detected endpoint around **147.17 degrees**, then continues lowering before Finish. Its final return is about **164.68 degrees** and its final model and rule results both indicate no incomplete extension. Do not describe this as eight of eight incomplete detections or override the observed return to fit the intended label. The physical reason for later straightening is not independently verified. The earlier nine-rep attempt's last extension is borderline, not clear.

All 41 counted returns resolve. Both normal sets and both incomplete-range attempts resolve their final return at explicit stable Finish. The elbow-moving set has a later small unfinished bend (about 10.76 degrees of detected travel); this resolves rep eight but adds no ninth count. Its physical cause is unconfirmed. Do not label that set a stable-Finish success.

## Verification completed

- Device metadata: vivo V2438, Android API 35, rear camera, portrait, v0.8-curl-agreement-coach, user-confirmed side view.
- Full fresh v0.8 saved-record replay matches within 1e-8, excluding actual speech attempts because offline replay does not fabricate dispatches: **five records, 41 reps, 1,988 frames**.
- Independent Python issue extraction, quality screening, standardization and logistic scoring match **82 issue outcomes**, maximum logit difference **0.0**. Correct selected-arm fields and joint indices used.
- Raw rules, learned outputs and final per-issue agreement match the contract. Raw model metadata confirms the same frozen Iteration 2 asset; every recorded session and rep has runtime speech participation enabled.
- Actual cue kinds, texts and cycle IDs match nominal replay. All dispatches follow candidate frames by 125–228 ms; freshness, repeated-message cooldown, model/rule eligibility, session identity and summary tallies pass.
- Missing-model replay preserves counts and makes every form result unknown. Core 31 compiled source hashes and replay-runner hash verified. APK and model hashes remain unchanged.

No thresholds, trained weights or production app source were changed. These are development phone trials by the original participant; they do not establish generalization to other people, camera positions, unseen errors or all elbow movement directions.

Detailed evidence: `phone-six-v08-audit-2026-10-07.json`; exact raw copies under `ml/data/development/phone-coach`. Reproduction scripts at workspace root: `work/audit_phone_six_v08.py`, `work/validate_phone_six_v08.py` (`--replay` regenerates JVM outputs using the verified saved runtime). Recovery inventory refuses to overwrite different evidence; preserve any replacement archive under a new name and a new inventory checkpoint.

## Exact next step

No repeat exercise recording and no new APK are needed. On the current app use **More options → Export recordings ZIP**, save a new filename on the phone, keep the app open until **“ZIP saved with … checks”**, then copy that completed ZIP to the computer and provide its path/attachment. One export contains all saved sessions. Audit the missing right-incomplete and right-elbow sets before marking all six intended conditions checked.

Panel guidance is recorded in `end-user-experience-contract-2026-10-07.md`. The next implementation stage should turn existing results into understandable coaching and summaries while retaining uncertainty and count accuracy. No frontend redesign has been implemented in this audit checkpoint.
