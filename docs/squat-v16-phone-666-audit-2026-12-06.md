# v0.16 first live reference-depth check — REP_AI666.zip

## Confirmed outcome and limits

**Subsequent owner confirmation:** “i correctle heared voice feedback.” Live voice audibility is therefore owner-confirmed for this recording. Earlier statements below that audibility was awaiting confirmation describe the initial audit stage; exact intended per-rep error labels still await confirmation. No additional recording is needed merely to prove the same voice path again.

Owner confirms **two setup references plus eight physical working squats**. New phone record counts exactly eight working reps and accepts exactly two references. Both models load; reference stays READY with no invalidation. All eight working depth checks are eligible, with no UNKNOWN results. Exact native replay reproduces both accepted references, every working decision, observer timing, assessment-close time and the seven logged speech events.

ZIP source `C:/Users/abdul/Downloads/REP_AI666.zip`,17,180,510bytes, SHA256 `22ecfbe1adb8c7c9c62089f5ea0f200b54526f3b178ca638340ced54797cf134`. Its16 older entries match REP3.zip byte for byte; only one new JSON/MP4 pair is new evidence. New session `squat_right_1796561558271_deb6c33d-5cee-413a-997a-68f30c577b4c`, app `0.16-reference-depth-coach`, selected Right. 552 pose samples over82.602seconds. All274 encoded MP4 frames decode. Actual MP4 presentation timestamps were used for source-frame comparisons, not a constant-FPS assumption.

| Working reps | Saved depth result |
| --- | --- |
|1,2,4 |Matched reference-depth range |
|3,5,6,7,8 |SHALLOW relative to the reference |

Actual bottom-frame comparison shows the two setup reps and working1/2/4 visibly reaching a similar deeper position; working3/5/6/7/8 stop higher, including intermediate-depth partials rather than only extremely tiny dips. This is a qualitative comparison to this session's references. The owner has not yet supplied exact intended per-rep error labels or confirmed hearing the cue, so do not compute accuracy/recall/F1 or claim independent clinical ground truth/audibility.

Speech log: READY, REFERENCE_ONE, REFERENCE_READY, SHALLOW_DEPTH on working3/5/7 and SHALLOW_TARGET on8. All were submitted successfully to Android TTS (`queued_by_tts`). Thus live, error-specific correction is wired to actual phone decisions; queued speech is not proof the owner heard it. Three regular shallow prompts plus final shallow/target prompt obey the8-second cooldown and final-rep priority design. No form correction logged on the three matched-depth working reps.

Reference support features0.11356804766892588 and0.07675418539693402; median target0.09516111653292994. Scope remains personal reference-depth adherence, not certification of all squat form or cross-person validated accuracy. Do not remove the two-reference dependency merely to simplify presentation.

## Product question: are references only testing/demo reps?

No. Under the shipped v0.16 approach, two complete reference squats are a **functional calibration requirement at the beginning of every squat set**. They do not enter the eight-rep working count. Removing the requirement needs a separately validated approach without a personal target, or another validated way of establishing it. The original knee-only model missed relevant moderate partials; it cannot simply replace calibration with an equivalent reliability claim. Keep the brief, explicitly explained setup in the live demo for now. Curl coaching does not acquire a new calibration requirement.

No app, threshold, training artifact or APK changes were made during this audit. No new recording is needed merely to repeat the same count check. Exact intended error order and audibility remain unconfirmed; a targeted follow-up can resolve them if necessary.

## Evidence and reproduction

Workspace `work/rep-ai/squat-phone-2026-12-06/rep-ai666/`: untouched new JSON/MP4, `audit-summary.json`, `reference-and-working-bottoms.jpg`, `native-replay-receipt.json`. Audit scripts `work/audit-reference-phone-666.py`, `work/AuditSquatReferencePhoneRecord.kt`, `work/replay-squat-reference-666.ps1`. Phone decoder/replay uses the existing compiled v0.16 classes and both pinned shipped model assets. No refitting or score-cutoff adjustment.
