# REP-AI finals planning — discussion draft, 15 October 2026

Latest steering, 5 November: owner prioritizes frontend discussion and chooses **Animated skeleton of my rep + correct demonstration** as the comparison medium. This supersedes the open primary-medium choice below. No original-user video requirement has been established. Detailed current direction: `docs/frontend-discussion-2026-11-05.md`. October calendar below is historical, not completed progress. No app changes during planning.

## Status and scope

The owner reports that the current work was presented at the FYP mid evaluation. Work now moves toward finals through gradual discussion and agreed milestones. This note records feedback and provisional planning only; no app, model, APK, dataset, or presentation changes are authorized by this discussion alone. The old one-week prototype deadline is historical and must not be assumed to be the finals deadline.

## Panel feedback supplied by the owner

> Overall, good work has been done so far and the work is largely complete, but two exercises and two models remain to be completed, so the team should speed up to finish on time. In the application, rather than just showing a count of incorrectly performed sets, mistakes should be recorded, summarized, and displayed to users along with direction and training animations so they can see their errors. The application should incorporate an avatar, video, or visual representation to demonstrate correct posture and provide visual comparisons showing users how to properly perform an exercise when a mistake occurs.

> Please review the feedback carefully and incorporate the relevant suggestions before the next evaluation.

## Baseline checked today

- Existing Android curl workflow has selected-arm counting, two issue-specific learned classifiers, biomechanical agreement and quality checks, short voice cues, and issue-specific set summaries.
- CurlCoachRecord stores session metadata, per-rep assessments, learned results, observations, and frames with pose measurements. Existing JSON output is not a saved camera video. Current UI does not supply a user-facing mistake replay/reference comparison flow.
- The local ml/data/raw snapshot contains BICEPT_CURL and SHOULDER_PRESS directories and no squat directory. This is not an inventory of the owner's complete Iteration 2 collection; full original folders/archives must be audited before assessing squat/press readiness or requesting new collection.
- Existing curl limitations, including same-person legacy evaluation and uncertain stored working-arm assignments, remain. The panel's positive assessment is not an independent model-validation result.

## Requirements versus decisions still open

1. Complete squat and shoulder-press training and live Android coaching. Interpret the panel's two remaining models as the two exercise deliverables; classifier/head counts depend on supported errors and available labels.
2. Make mistakes inspectable: exercise, set, rep, supported issue, assessment availability and specific next action. The panel did not establish whether recording must include original camera video.
3. Connect a detected mistake to a matching correct-posture demonstration and visual comparison. Choose a suitable implementation among reference video, animation, pose visualization or avatar; all three media types are not mandatory.
4. Validate the complete user experience as well as the classifiers: false corrections, missed errors, per-issue assessment coverage, count errors, feedback latency and visual alignment.

## Provisional product experience for discussion

Choose exercise, see one short relevant demonstration, perform a set with live counting and brief guidance, review issue-specific results, then open a flagged rep to compare the user's observed motion with a validated reference and read/hear one correction. The proposed comparison is not yet implemented. Retain uncertainty rather than labelling an unassessed rep correct. Present detailed review after the set; use brief cues during movement. Minimize pre-recording instructions as previously requested.

## Provisional sequence, not a committed schedule

1. Confirm finals deadline and expected visual evidence. Audit the full squat/press dataset early and define supported errors and camera views.
2. Design one complete curl mistake-review example to agree the user experience and the recording/reference requirements.
3. Develop and validate squat/press features and models, integrating one exercise end to end at a time. Select order based on actual data readiness; do not assume curl architecture transfers unchanged.
4. Reuse the agreed mistake-review, visual-reference and history components across all three exercises.
5. Conduct broader user/device testing and final live-demo preparation. Preserve the existing working curl baseline throughout development.

Model/data work and visual design can proceed alongside one another once requirements are settled; do not postpone discovering dataset gaps until after UI work.

## Owner answers and planning baseline

- Expected final evaluation: 30 November through the first week of December 2026. Plan against the earliest date, 30 November; from 15 October this is approximately six and a half weeks. Exact appointment remains unconfirmed.
- Owner describes the mid-evaluation live curl demonstration: deliberately performed two shoulder-drift error reps and one incomplete-range rep; connected a speaker to the phone for audible output; used LetsView to display the app on a laptop connected to the projector. These are owner-reported demonstration conditions, not a newly audited record of classifier decisions or detection accuracy.
- The description does not explicitly answer whether original-user-video replay was required. The written feedback permits an avatar, video or other visual representation, but does require meaningful mistake display, correction and comparison. Treat the implementation medium as an open design choice; do not claim the panel approved a specific medium.
- Owner confirms the team can record short correct-posture reference demonstrations and can arrange 2–3 additional people for testing. Dates, people, final reference content and recording/retention details are not yet agreed.
- Owner explicitly re-emphasizes visual correct-posture demonstration and mistake-specific comparison as a core finals requirement. Treat this as an essential product deliverable alongside the remaining exercise models, not optional polish to defer until the end.

## Provisional calendar for discussion

- 15–21 October: audit complete Iteration 2 squat/press collection; agree supported errors/views and one mistake-review design.
- 22 October–8 November: develop, evaluate and integrate remaining exercise pipelines, with shared mistake-review foundations progressing alongside them.
- 9–15 November: complete and verify the visual-guidance and review flow across the three supported exercises.
- 16–29 November: broader evaluation, repairs, documentation and live-demo rehearsal. Testing also occurs throughout development; it is not deferred to this window.

These are planning targets, not a committed completion estimate. Dataset audit and team availability may require scope/order changes. Aim for a complete feature candidate by 15 November to leave two weeks before the earliest evaluation.

## Next decisions

First bounded milestone: a compact exercise-readiness table for squat and shoulder press (available labels, unique sessions/reps, participants, stored features, camera-view information, gaps) and an evidence-based recommendation of which exercise to implement first. Audit original source collection, not only the curl project snapshot. Do not launch training or request wholesale new collection before checking existing material.

Reference demonstrations and 2–3 additional testers are now confirmed as available in principle; do not repeat those availability questions. Keep final evaluation recordings separate from training/tuning. Additional people improve the evaluation scope but do not automatically establish broad generalization. Local recording/retention and the final comparison medium remain open. No app implementation started.

## Core visual-feedback requirement, reinforced by owner

Plan and validate one complete bicep-curl mistake example early, alongside the squat/press data audit. Proposed experience: brief issue-specific voice/text and a correctly aligned posture highlight during the set, followed by a saved rep review showing the user's observed movement beside a relevant correct-reference demonstration and one actionable instruction. Live highlighting, replay and comparisons remain proposed work, not existing features.

Reference clips recorded by the team are a candidate medium explicitly compatible with the panel's video option. Their form, camera view and explanatory value must be reviewed before they become app guidance. A custom avatar is not required by the supplied wording. The comparison must relate to the detected issue, not merely show a generic exercise video. Actual-user video requires new capture functionality; landmark-based review is another candidate whose sufficiency/alignment must be checked.

Acceptance for each supported error: preserve the issue and rep identity in saved history; show a faithful representation of the relevant observed movement; show a matching correct-posture example; make the difference and correction understandable; preserve unassessed status where evidence is insufficient. Verify visual timing, side/mirroring and pose-overlay alignment. Resolve the exact visual medium through the next design discussion before implementation. Aim to reuse the same review structure across curls, squats and shoulder press.
