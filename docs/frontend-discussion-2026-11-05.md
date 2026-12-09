# REP-AI frontend discussion — 5 November 2026

## Current user direction

Owner supplies the written mid-evaluation feedback again and explicitly prioritizes frontend discussion now. Do not divert this step into dataset auditing, model training, or implementation. Build on the existing curl app and preserve its assessed/unknown distinctions. Earlier October schedule is historical; earliest expected final evaluation remains 30 November 2026.

The panel requires meaningful recorded mistake summaries and visual correct-posture demonstrations/comparisons. This is a functional frontend deliverable, not solely a colour/layout refresh.

## Confirmed comparison choice

Current implementation steering: owner subsequently instructed continuation. The laptop preview now includes an authored illustrative 3D reference guide beside the unchanged recorded user skeleton, with side/angled viewing and recorded-reference fallback. No paid API/network/asset dependency; guide technique remains unreviewed. See `docs/frontend-avatar-checkpoint-2026-11-05.md` for actual verification and next step. This is not yet Android integration.

Persistent owner constraints: visualizations must be very easy to understand, and the FYP must not depend on paid APIs. The initial 3D feasibility discussion has progressed to the authored laptop guide above. Preserve the existing personalized replay choice. Distinguish a curated 3D reference demonstration from retargeting the user's measured pose onto a 3D body (more demanding, with depth/occlusion/missing-joint limitations). Rendering is local computation; no paid avatar-generation service is required. Existing user replay retains 2D normalized coordinates, so do not claim validated 3D user reconstruction. Prioritize understandable fixed views, a clearly identified issue region and one short instruction. Reference motion must be reviewed for exercise technique. The current procedural mannequin uses no external assets; any later imported asset needs its own reuse-rights check.

Asked which mistake-review medium the owner prefers. Owner chose: **Animated skeleton of my rep + correct demonstration**. This is now the primary design direction. Do not repeat the video-versus-skeleton question or assume original camera-video capture is required. The owner has already confirmed availability to record reference demonstrations and arrange 2–3 additional testers.

The user skeleton must be replayed from their recorded landmarks/timestamps with the correct rep identity, selected side, geometry and orientation. Do not synthesize idealized motion, silently smooth away real mistakes, bridge unreliable tracking as certainty, or describe it as original video. Existing curl records contain landmarks/geometry/assessments, but sufficiency and coordinate/timing alignment must be verified before claiming a working replay. The format of the correct demonstration can be a reviewed reference clip; exact reference content/presentation remains to be designed.

## Proposed user journey for discussion

1. Exercise selection: straightforward entry to supported exercise workflows; never imply unfinished squat/press coaching already works.
2. Brief setup: selected working arm for curl, short supported-view confirmation, voice control and countdown. Preserve prior preference against lengthy pre-recording instructions.
3. Live exercise: camera preview, large rep count, one current action, tracking status separate from posture feedback. Temporal form feedback identifies the latest assessed rep, not instantaneous correctness of every frame. Any pose highlights require verified preview transforms and clear assessment timing.
4. Full-page set result: counted reps, per-issue flags and assessment coverage, unassessed results, next action and a way to review the relevant mistakes. These are proposed UI changes; the current result is a dialog.
5. Mistake review: actual rep number, animated skeleton of recorded movement, corresponding correct demonstration, one short corrective explanation, and replay controls. Label user motion/reference clearly; use compatible views and phases. Unknown tracking/assessment remains visible rather than turning into a red/green claim.
6. History: reopen previous saved sets and their supported mistake reviews without exposing raw JSON to ordinary users. Per-issue flags may overlap on a rep; do not sum them as distinct incorrect reps without deduplication.

The above flow is proposed, not yet approved screen-by-screen. Primary next design topic is the mistake-review screen, because it defines how the panel's core visual-feedback request will be met. Agree layout/content/behaviour on one curl example before implementing and applying it to other supported issues/exercises.

## Review-screen starting proposal

Owner subsequently authorized this experiment. The laptop preview now implements the translucent fixed-view body surface plus unchanged skeleton, and optional skeleton lines on the guide. The Show skeleton preference applies to both figures; recorded view remains fixed. See `docs/frontend-recorded-avatar-checkpoint-2026-11-05.md` for the verified scope and remaining limitations. This supersedes the proposal-only status below; Android integration and true 3D user reconstruction are still not implemented.

Latest user feedback for assessment, not yet an implemented feature: can the user's recorded movement drive a 3D-looking avatar with the pose skeleton visible inside? Recommended design is two similarly styled human figures: personal recorded movement with a quiet translucent surface and solid skeleton overlay, plus the technique guide, matching side view/framing. Use one correction, per-rep issue-region emphasis and honest uncertainty. A fixed-view volumetric depiction that preserves recorded projected joints is a reasonable first experiment. Do not claim accurate full 3D reconstruction or permit arbitrary user-avatar rotation without validating depth and retargeting.

Actual source check: original phone JSON LandmarkSample contains x/y/z, visibility and presence. The current ten-clip preview extraction retains x/y and confidence, not z. Originals store normalized image landmarks, not a separate world-landmark output. MediaPipe normalized z is depth relative to hip midpoint, distinct from its world-coordinate output; source: https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker. Availability of z is not validation of faithful anatomical depth/occluded limbs.

Next proposed feasibility check: one known upper-arm-movement rep, rendered as translucent human surface plus its unchanged recorded skeleton. Verify projected shoulder/elbow/wrist positions, preservation of upper-arm deviation, visibility gaps and start/peak/return before replacing the current replay design. No avatar smoothing that removes errors, no manufactured hidden-arm certainty, no new training or paid services. This proposal awaits the next design/implementation direction; no source edits made for this feedback assessment.

Use a simple upper-arm-movement example: identify the selected rep; display the user's animated skeleton and a short correct reference; indicate the relevant upper arm only where evidence supports the assessment; explain one correction; allow replay/slow replay. Do not infer frame-specific error onset solely from a per-rep classification. Reference playback should demonstrate the corresponding movement phase; do not claim automatic synchronization/alignment until built and tested. Portrait layout and legibility should guide panel placement; side-by-side versus stacked arrangement remains a design choice.

## Status

An interactive laptop design draft has now been created using actual saved landmarks/assessments, with movement review, recorded normal-example comparison, set results and three saved test sets. Script/markup and pure logic checks passed, but browser visual verification is blocked by the computer-use tool's inability to identify the current browser URL. Treat this as a draft awaiting visual review; see `docs/frontend-preview-checkpoint-2026-11-05.md`. No Android source, model parameters, APK, original recording data or presentation changed. Existing v0.9 remains the working phone baseline. The replay is a laptop prototype, and its normal-example reference awaits review. Visual implementation needs meaningful integration/testing; no accuracy guarantee from UI work.
