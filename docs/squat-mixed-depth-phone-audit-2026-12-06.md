# Mixed-depth phone audit — 6 December 2026

## Outcome and label limits

Owner supplied `C:/Users/abdul/Downloads/REP AI 4.zip`, 9,451,438 bytes. It contains the exact previous three records/videos plus three new right-selected v0.15 sessions (counts0,2,4). Owner reports about four repetitions with full-body framing in the latest set and is unsure which/how many were deliberately shallow. Do not convert that uncertainty into ground-truth rep labels or claim a numerical shallow recall/accuracy.

The latest set counted4, with **3 REFERENCE_DEPTH decisions,1 UNKNOWN and0 SHALLOW**. Only READY was queued for speech. Therefore no missing shallow speech event explains the result: the classifier/policy did not produce a shallow decision. This is partial evidence that counting works with the right tracked side and adequate framing; robust counting and shallow coaching are not yet accepted/validated.

## Evidence

Source/extracted files and receipts: workspace `work/rep-ai/squat-phone-2026-12-06/rep-ai-4/`. Latest record: `squat_right_1796548582654_620d220e-56c1-4169-838e-4e4a07fa91b5.json`. GPU model loaded successfully on Vivo V2438; stream~6.67 observations/s, max source gap201ms. There are video-visible earlier movements before the first counted rep with incomplete framing/weak landmarks. Those do not become approved complete cycles. Owner's approximately four full-view reps are the relevant stated counting check, not a claim of eight valid observed reps.

The preceding new right session (`...8509152...`) has two complete counted reps, both eligible/reference-depth with P10 features52.15 and50.31. Its leading movement starts before adequate cycle endpoint evidence. The first new right session (`...8301405...`) has0 complete reps due to invalid, weak or missing leg measurements. Full-body framing and the quality/readiness UI still need attention.

### Latest counted reps

Times are relative to the saved MP4 origin. Values are the trained raw pixel-knee P10 feature, not anatomical depth recommendations. `REFERENCE_DEPTH` refers only to the learned depth category, not overall correct exercise form.

| Counted rep | Observed bottom | Feature | Saved result | Reason |
| --- | --- | --- | --- | --- |
| 1 |17.851s |unavailable |UNKNOWN |13/19 reliable samples, max reliable gap600ms,2 reliable bottom samples; frozen gates fail |
| 2 |25.951s |104.883 |REFERENCE_DEPTH |uncalibrated shallow score0.1394 |
| 3 |29.601s |92.311 |REFERENCE_DEPTH |score0.02460 |
| 4 |33.851s |80.757 |REFERENCE_DEPTH |score0.004546 |

Contact sheets and four counted-rep bottom frames were visually inspected. Later counted movements are visibly less deep than the first deep movement. That relative difference alone is not a definitive per-rep error label. The owner's intended shallow attempts are not yet mapped to independently reviewed error labels.

Evidence files: `latest-counted-rep-evidence.jpg` (original video frames with actual app decisions), `angle-landmark-check.png` (saved landmarks on matching encoded frames; raw frame angle differs from whole-cycle P10), `mixed-set-analysis.json`, `audit-summary.json`, and `core_replays/`.

## Model/representation finding

The frozen model was fit to one trainer using91 windows. Fitting reference feature range70.806–120.465, median97.207 (45 windows); fitting shallow range111.719–155.453, median142.128 (46 windows). Categories overlap. All three eligible new features fall inside the observed fitting-reference range and below the minimum fitting-shallow feature.

Under the unchanged logistic model/margin, the diagnostic reference boundary is107.817 and shallow boundary126.560; these are learned score boundaries, NOT prescribed exercise angles. These three examples also predict the negative/reference class under the raw0.5 classifier. Relaxing the uncertainty margin or changing speech alone would not resolve them. Lowering thresholds ad hoc to fit this video could also change decisions on original reference-depth data.

This is evidence of a possible feature/label-definition and cross-person generalization limitation, rather than a demonstrated Android arithmetic bug. The available uncertain labels do not establish an exact false-negative count. Review the operational shallow definition and representative original/new bottom frames; then evaluate additional side-view depth geometry (for example, normalized hip-to-knee vertical position) on development data before proposing a new version. The exploratory hip-position values saved in `exploratory-depth-geometry.json` are unvalidated hypotheses, not deployed rules or clinical targets.

## Independent checks performed

- Replayed all6 sets, on both sides, through compiled v0.15 session/feature/model code. Originally selected-side counts, event clocks/statuses, feature exclusions and decisions reproduce the saved phone results. Latest right replay remains4 /3 reference /1 unknown.
- Decoded all three new MP4s (61,54,144 frames); every sampled original encoded timestamp matched a saved phone pose timestamp.
- Re-estimated CPU pose using the same lite model/MediaPipe version on each saved frame. Median absolute matched reliable knee-angle difference for the latest video is1.489 degrees (66 paired reliable frames). On the lower-rate saved video, diagnostic phone/CPU P10 values for counted reps2/3 are105.895/106.079 and95.679/95.458. Rep4 differs89.647/99.785. Saved video is lower-rate than original pose analysis: these are diagnostic comparisons, not full-rate feature/quality parity or an accuracy evaluation. They do not support a gross orientation/math error as the explanation for the first shallower examples.
- Confirmed previous ZIP entries are byte-identical duplicates, not new training examples. Frozen v1 model SHA remains `60ab40012a9d57e26386e2d9e172807252f16e17a8e5922e22a356cd72bd6d40`. No app source, model parameters, thresholds or APK changed in this audit.

## Next bounded work

Use existing videos for a depth-definition/feature audit, including manually reviewing candidate error exemplars and assessing stronger representations on development data. Preserve v1 and do not tune against its explored reserved test or relabel the brother's uncertain examples as known errors. Phone clips are now explored failure-analysis/development material, not an untouched final test. A candidate v2 needs versioned labels/configuration and fresh validation before claims of improvement. Add visible selected-leg/framing readiness checks and clearer per-rep unassessed explanations as a separate integration task. No more workout recording is required merely to repeat this diagnosis.

Reproduction: global Python3.10 `work/audit-squat-phone-export.py <ZIP> <output-directory>`; video env Python `work/inspect-squat-phone-video.py <directory> squat_right_`; `work/replay-squat-phone-export.ps1 -AuditDirectory <directory>`; video env Python `work/compare-squat-phone-pose.py <directory>`. The original training split and final evaluation remain unchanged; no new accuracy/F1 is reported.
