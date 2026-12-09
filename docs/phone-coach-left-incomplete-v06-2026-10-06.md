# Latest left-arm incomplete-extension trial — 6 October 2026

**Owner reports six reps in the last recording. The app counts six; both the trained extension model and the current rules flag incomplete extension on all six. Movement is NEGATIVE/NOT_OBSERVED on all six, with no unassessed issue outcomes.** The owner thinks voice was heard three times, possibly four; exact playback is not logged and that number is not independently confirmed.

## Archive selection and provenance

`C:\Users\abdul\Downloads\REP_AI_curl_sets_Left.zip`: twenty-three JSON entries, nineteen byte-identical to `Left_Curl_Bicept.zip`, four new entries. ZIP integrity passes. Archive SHA256 `821e7b91b8e7d628366564f74f5fb7b17d80207508beb3238ac8e20eb9cdc5d7`.

| New recording start, Pakistan time | Logged count | Scope |
|---|---:|---|
| 22:13:02 | 0 | Short unfinished attempt; inventory only |
| 22:13:31 | 7 | Inventory only; six logged extension positives, final negative |
| 22:15:04 | 7 | Inventory only; seven logged extension positives |
| **22:16:26** | **6** | **Owner's latest set; fully audited below** |

Do not apply the owner's six-rep report or intended per-rep labels to the earlier attempts. They are retained byte-identically, but their physical counts and exact form have not been confirmed.

Latest entry: `coach_left_1791306986944_9044e9f3-9246-4f56-9858-866feb16f4b5.json`; SHA256 `eb57d60ff7b4ad357df62e1da48552558016839a4677b4ea294a550d4bac5460`. v0.6, vivo V2438, left selected, rear camera, user-confirmed side view.

The frozen model bundle `iteration2-issue-models-v1`, SHA256 `a7f25ab79bae3f040440043f7145e5b131f18aae21c0ba2fa97be8975435630e`, and training provenance match. No model-load issue. This set is fresh after freezing the model, and was not fitted or used for threshold changes.

## Latest set results

| Rep | Returned elbow angle, pixel geometry | Trained extension | Trained movement | Rule result |
|---|---:|---|---|---|
| 1 | 124.60° | Positive | Negative | Incomplete extension present |
| 2 | 140.96° | Positive | Negative | Incomplete extension present |
| 3 | 137.69° | Positive | Negative | Incomplete extension present |
| 4 | 131.59° | Positive | Negative | Incomplete extension present |
| 5 | 129.22° | Positive | Negative | Incomplete extension present |
| 6 | 126.57° | Positive | Negative | Incomplete extension present |

All twelve learned issue inputs pass their joint confidence, visibility, geometry and timing checks. All 242 frames over 26.184 seconds pass basic counting quality; median gap 100 ms, maximum 151 ms. Rule shoulder spans are 3.165–6.192 degrees; torso-relative elbow spread 0.0449–0.0728. These support the saved no-movement-flag outcome for these windows; they do not independently prove physical absence of all movement.

## End of recording and voice uncertainty

All six returns resolve before Finish. After the sixth count, the measured elbow bends from approximately 126.57 to 39.03 degrees, then ends near 43.08 degrees. This is a substantial additional bend, unlike the small post-set drifts in earlier trials. It opens an INCOMPLETE observation (`stopped_before_endpoint`) that is not counted as a seventh completed rep. In follow-up, the owner thinks they may have bent the arm upward after rep six, which is consistent with the trace but is a tentative recollection. This is not a stable-Finish test, and the matching total does not independently verify every physical rep boundary.

Expected form cue: **“Lower the weight a little further with control.”** The owner tentatively recalls a reminder about lowering further in follow-up. Nominal replay using received-frame times permits cues on reps **1 and 4**. Rep 3 arrives **94 ms short** of the eight-second repeat interval; actual UI callback timing is not logged, so different delivery delays could change which cues are allowed. Three cues are possible under such a timing difference; this is an inference, not observed playback. The owner's approximate three-or-four recollection must remain separate from the nominal two-cue replay. Four form cues are not established by the saved evidence. No eight-reached announcement is expected.

## Verification and next step

Independent raw-input extraction using LEFT fields/joints reproduces all twelve numeric learned features/scores exactly and matches all quality decisions. Recomputed landmark angles, smoothed returns, measurement windows and rule statistics agree. Full JVM replay reproduces every serialized latest-record field within tolerance 1e-8. Disabling learned logging preserves counts, returns, rule assessments and the incomplete tail event.

No app, APK, model, training or parameter change. **Trained checks still log predictions; speech and ordinary form summaries remain rule-based.** This is one same-owner/device intended incomplete-extension trial. It does not establish left-arm elbow-error detection, independent physical-form truth or general accuracy.

Evidence: adjacent `phone-coach-left-incomplete-v06-2026-10-06.json`, including the four-entry inventory and owner-confirmation fields; private copies under `ml/data/development/phone-coach`; workspace `work/audit_coach_left_incomplete_v06.py`, existing `work/ReplayFreshCurlV06.kt`, and `work/phone-left-incomplete-v06-replay`.

Next small trial: five deliberate **left-arm elbow-moving curls**, with otherwise normal lowering, Left arm selected and left side nearest the stationary camera. Keep the test separate from incomplete lowering. Hold lowered after the last completed rep and remain in view for Finish. Audit before deciding the conservative learned-feedback policy. Preserve the tentative nature of the owner's ending/audio recollection; no repeat of this set solely to reconstruct memory.
