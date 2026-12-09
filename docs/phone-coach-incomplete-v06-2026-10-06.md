# Fresh v0.6 incomplete-extension phone audit — 6 October 2026

**Six physical attempts reported; six counted; all six assessed and flagged for incomplete extension by both the trained model and the current rules.** Neither system flagged upper-arm movement. No rep was left unassessed, including the final rep.

The owner reports: “so 6 incomplete range curls were performed i think i heard lower.... voice twice or thrice”. The preceding test instructions explicitly defined incomplete range as stopping lowering before full straightening. This records intended error and approximate audio feedback, not independent video truth for every rep.

## Record and model identity

- Archive: `C:\Users\abdul\Downloads\incomplete range.zip`; SHA256 `192a6184a0cb28ede88c5720516e1459aaecb499abbc01e7bebd62e98e03889a`.
- Seventeen JSON entries: sixteen byte-identical to `REP_AI_curl_correct.zip` and one new record. ZIP integrity passes.
- New record: `coach_right_1791288367037_f5ce364a-eb35-4101-9122-4bc620f7e9af.json`; SHA256 `c761fbc679f810a3b329899ba9dcbbe5cfe3e4a84a8267144151a783a3cc31d6`.
- Recorded 6 October, **17:06:07 Pakistan time**; vivo V2438, v0.6, right arm, rear camera, user-confirmed side view.
- Frozen model `iteration2-issue-models-v1`, bundle SHA256 `a7f25ab79bae3f040440043f7145e5b131f18aae21c0ba2fa97be8975435630e`; no load failure, training provenance matches.
- These models were fitted using Iteration 2 JSONs, union 400 original reps/50 sessions. This recording was collected after the model freeze and was not used for fitting or tuning.

## Results

| Rep | Returned elbow angle, pixel geometry | Trained incomplete-extension check | Trained upper-arm-movement check | Rule assessment |
|---|---:|---|---|---|
| 1 | 139.21° | Positive | Negative | Incomplete extension present |
| 2 | 139.80° | Positive | Negative | Incomplete extension present |
| 3 | 142.55° | Positive | Negative | Incomplete extension present |
| 4 | 140.56° | Positive | Negative | Incomplete extension present |
| 5 | 142.87° | Positive | Negative | Incomplete extension present |
| 6 | 134.97° | Positive | Negative | Incomplete extension present |

The table's pixel-angle measurement is used by the rules. The learned extension feature is a separate normalized-coordinate return percentile, ranging 123.35–132.49 degrees here; these are not interchangeable anatomical measurements. Every learned issue passes its quality screen. All 319 frames over 34.620 seconds pass counting quality; gaps range 50–200 ms, median 100 ms.

Rep six resolved at explicit Finish, 1.168 seconds after its count. Latest frame age was 116 ms, recent smoothed-angle span 0.340 degrees, and peak-to-final difference 2.628 degrees, both within the existing 3-degree allowance. This successful Finish does not erase the earlier normal-set Finish limitation.

## Voice and verification

The expected rule-based cue is **“Lower the weight a little further with control.”** Using received-frame times as an approximation for UI delivery, the eight-second repeat gate allows cues for reps **1, 3 and 5**, as the following curl starts. Finish assesses rep six without a new form voice cue. This is consistent with the owner's approximate two-or-three report; exact playback count/full wording is not logged or independently confirmed. No eight-reached announcement is expected for this six-rep set.

Independent extraction from raw observations reproduces all **12 trained issue features, scores, quality decisions and outputs**, with zero numeric differences in this case. Selected-arm landmark angles, smoothed return angles, exact measurement windows, movement statistics and Finish gates also agree. Full JVM replay reproduces every serialized phone-record field within numeric tolerance 1e-8. A second replay with learned logging disabled preserves counting, boundaries and rule assessments.

**The trained model is still in experimental logging mode. Voice and ordinary form summaries remain rule-based.** Their agreement in this one fresh error trial supports further validation; it does not establish general accuracy, reliable elbow-error detection or left-arm performance. No source, model, parameter or APK changes were made.

## Saved evidence and next step

Full measurements and verification: adjacent `phone-coach-incomplete-v06-2026-10-06.json`. Byte-identical private record: `ml/data/development/phone-coach`. Reproduction: workspace `work/audit_coach_incomplete_v06.py`, existing `work/ReplayFreshCurlV06.kt` and its compiled runtime, with outputs in `work/phone-incomplete-v06-replay`.

Next small test: **five right-arm curls with deliberate upper-arm/elbow movement**, using the same stationary side view and otherwise normal lowering. Hold the lowered position briefly after the last rep, remain in view for Finish, export and report any correction heard. Left-arm testing and a frozen conservative learned-feedback policy follow separately. Do not retrain or promote learned speech from this result alone.
