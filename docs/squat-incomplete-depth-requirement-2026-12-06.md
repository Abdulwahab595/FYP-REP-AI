# Incomplete-depth requirement and REP3 audit — 6 December 2026

**Historical audit at v0.15; implementation status superseded:** owner subsequently approved continuing the reference approach and requested live error-specific speech. Verified v0.16 now implements two separate setup reps and reference-relative working-set coaching; fresh phone validation remains pending. Resume `squat-reference-depth-v16-checkpoint-2026-12-06.md`. Statements below about a pending preference/no Android changes describe the earlier investigation stage and are retained as evidence history.

## User requirement supersedes the narrow clear-shallow demo check

Owner supplied `C:/Users/abdul/Downloads/uu.mp4` and `C:/Users/abdul/Downloads/REP3.zip`, saying shallow detection only seems to work when lowering is extremely small and asking to flag incomplete depth generally. Clarification: “i mean if complete squat not done like bending that is called deep is not done.” The goal includes substantial partial squats that stop short of intended complete depth, not merely tiny dips. **Do not ask the owner to make errors progressively more extreme just to obtain a presentation warning.** The narrow v0.15 positive result does not meet this broader goal.

The owner did not explicitly choose a parallel-depth versus a deeper personal target in response to the earlier question. A subsequent text preference question about two comfortable complete reference reps before coaching is currently pending. Do not assume its preselected answer was submitted. No new physical set is needed simply to repeat the old narrow detector's test.

## Careful source audit

All63 frames of `uu.mp4` decode (478×850,30.0016fps,2.067s). A densely sampled contact sheet was visually inspected: one short down/up dip, greatest visible lowering around0.5s, with hips remaining high. It does not show the full reference range or establish a calibrated joint-angle measurement by itself. Do not assert it is the exact same encoded event as a ZIP rep; it demonstrates the same movement type.

REP3.zip is12,910,125 bytes and contains the exact previous6 sets/videos plus2 fresh RIGHT-selected v0.15 sessions. Old entries were verified byte-identical. Source/audit data: workspace `work/rep-ai/squat-phone-2026-12-06/rep3/`; inspected original-frame evidence `depth-goal-mismatch-evidence.jpg`, `uu-dense-contact.jpg`, and the2 new source contact sheets. The two new MP4s decode fully (164 and56 frames).

### Main new five-rep set

Session `squat_right_1796551706727_e2ed7aa9-2b66-4794-bace-261ff16a2dda`. All5 counted reps pass the existing feature-quality gates. Therefore weaker tracking or dropped quality is not an explanation for the missed partial-depth result in this set.

| Rep | Video bottom | Visual range relative to the first two | v0.15 result | Knee P10 |
| --- | --- | --- | --- | --- |
|1 |13.354s |Deep reference-type movement |REFERENCE_DEPTH |45.173 |
|2 |18.754s |Deep reference-type movement |REFERENCE_DEPTH |49.561 |
|3 |26.557s |Substantial but incomplete relative to those references |REFERENCE_DEPTH |91.584 |
|4 |36.166s |Incomplete relative to those references |UNKNOWN (model margin, not measurement quality) |111.963 |
|5 |43.967s |Very limited lowering |SHALLOW |151.754 |

SHALLOW_DEPTH speech was queued by TTS for rep5. This is a logged speech submission, not independent proof of audibility. Before these squats, the video includes torso bends which were not counted as complete knee-bend cycles. End camera movement produced an interrupted fragment, not an extra rep.

The second fresh session `...1796552286280...` contains1 completed short squat (P10139.261,SHALLOW; correction queued), plus an unfinished later movement excluded at Finish. Thus the ZIP confirms the narrow positive path but **not broad incomplete-depth coaching**.

The current one-trainer knee-only model considers many less-deep patterns reference-like. Its learned decision boundaries are not universal anatomical depth targets. Source video and existing data now establish a target-definition/generalization problem, not merely a missing voice or reuse of an old front-view counter. Per-rep labels here describe depth relative to the demonstrated complete movements; they are not independent clinical judgements about all exercise technique.

## Reference-aligned candidate investigated offline

Config `ml/config/squat_reference_alignment_v1.json`; code `ml/tools/explore_reference_aligned_depth.py`; result `ml/data/squat/v2-development/reference-alignment-investigation.json`.

Uses the thigh-position logistic head already trained on91 original fitting cycles; **no phone query examples refit its weights or choose thresholds**. The original fitted reference features provide a recording-equal weighted-median anchor0.41004594794. Two reliable, user-declared complete reference reps set a live baseline, and the working feature is centered relative to that baseline before applying the trained head. Same0.8/0.2 score margin and cycle-quality guards remain. This is personalization of the input/target, not proof that every person should reach the same absolute depth.

On the explored five-rep record, the first2 deep reps qualify under existing quality and both the old knee head and uncentered thigh-head reference checks. Their live reference median is-0.25506693634; spread0.01452382221. Reference alignment then flags queries3/4/5 SHALLOW. Their differences from the reference are0.70465/0.70460/1.15724. This is a promising DEVELOPMENT hypothesis for the broader goal, not an independent accuracy result or deployed correction.

The exact affine model transformation was checked across1,681 numeric cases. The two reference/support reps are not independent evaluation examples; their resulting reference scores are expected under centering and must not be reported as successful normal-control validation. Need fresh normal and partial query reps after setup before claiming improvement. Existing phone recordings have already been inspected and may only be reported as explored diagnostic/development evidence.

### Outstanding decisions and validation

- Owner's preference for a2-reference-rep flow is pending. A minimal eventual flow could use the first2 declared complete reps to establish target depth, then coach subsequent working reps; whether those reps count toward the set must be explicitly designed and explained.
- Reference tracking confidence does not certify correct technique. A poor, deliberately shallow or inconsistent reference creates a poor target. Reference acceptance, consistency, expiry on side/person/camera changes and a reset/retry path must be designed/tested before integration.
- Keep the target comfortable and controlled, ideally agreed with the trainer. Do not force the deepest possible squat on everyone. NASM describes individual differences and controllable range: https://www.nasm.org/resource-center/blog/training/biomechanics-of-the-squat . NSCA uses approximately parallel thigh position in its squat technique guidance: https://www.nsca.com/education/articles/kinetic-select/anaerobic-and-muscle-endurance-development/ . Neither validates the image-based thresholds here.
- Clear shortfalls should be detected; small differences near a target and poor tracking still require uncertainty handling. Do not promise perfect detection of every millimetre of incomplete depth from one phone camera.
- The current calibrated hypothesis uses relative, uncalibrated scores and extrapolation under a new person/target offset. It requires explicit target-adherence semantics, not a global claim of clinically correct form.

## Artifacts preserved

No Android source, shipped asset, APK or frozen v1 model was changed. The previous uncalibrated v2 feature alternatives remain unpromoted. Original v1 model SHA256 stays `60ab40012a9d57e26386e2d9e172807252f16e17a8e5922e22a356cd72bd6d40`. Current installed APK is still v0.15. Do not present the new aligned behavior as already available on the phone.

Receipt `work/rep-ai/squat-phone-2026-12-06/rep3/rep3-analysis-receipt.json` records source hashes, duplicate verification, current results and speech logs. All original ZIPs/MOVs/MP4s stay unchanged. Next bounded work after choosing the reference workflow: implement/test a versioned reference-depth policy and reference validation, then Android feature/math parity, build/regression checks, and a precisely labelled live support-plus-normal/partial test. Frontend polishing is secondary to the broadened depth decision.
