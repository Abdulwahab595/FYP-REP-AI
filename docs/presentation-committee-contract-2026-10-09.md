# FYP-2 mid presentation contract — 9 October 2026

## Owner-confirmed scope

- Overall exercise scope includes bicep curls, squats and shoulder press.
- Iteration 3 demonstrates trained bicep-curl models integrated with live Android coaching.
- Iteration 4 focuses on training models for squats and shoulder press and integrating their live coaching feedback into the mobile app. This is a definite project workstream, not an optional suggestion. Architecture, supported errors and validation must be established as that work proceeds; do not promise TCN or a specific accuracy before evidence.
- The previous evaluated mobile app was a dataset collection tool: exercise selection, performing the exercise, then saving computed features to exercise JSON. It was not a mature end-user coaching interface.

## Complete faculty feedback as supplied by the owner

> Overall satisfactory deliverables Implemented modules should have been properly integrated in mobile app, such as, generation of JSON file would have been presented meaningfully. Focus on end-user perspective while developing the app. work on UI and eas of use for end user. Incorporate the suggestions of the panel Must consider the user perspective to guide user properly. Either by voice assistant or mark posture during video. Good work so far. Keep it up Satisfactory. Improvements are suggested The work was according to plan but the front end needs major revision.

Interpretation for slide development: the panel accepted progress/deliverables and requested stronger mobile integration, meaningful presentation of generated data, end-user usability, major frontend revision and user guidance through voice OR posture marking. Both voice and overlay are not mandated by that wording. Current v0.9 already offers live counts, spoken corrections and meaningful set summaries; the planned frontend revision and overlay are not yet implemented. Do not claim that all faculty feedback is fully resolved. Compare against the actual collection-tool baseline, rather than treating the previous app as an already established coach.

## Committee format supplied by owner

- Consolidate presentation, code, demonstration materials and supporting evidence on one laptop.
- Mandatory uninterrupted presentation: 4–5 minutes. Owner plans 5 minutes of presentation and the next 5 minutes for live demonstration.
- Demo videos are not accepted. Show a working live system; old demo-video slides are superseded.
- Budget: 1 minute goals/objectives, 1 minute response to final FYP-1 feedback, 2 minutes progress since final FYP-1, 1 minute remaining work until final FYP-2.

## Collaborative authoring workflow

Owner explicitly asks to discuss and agree on the outline, then develop each slide individually with approval or rejection. Do not generate an entire replacement deck or finalize all slide text in one pass. Earlier 20-slide speaking notes and 23-slide guide remain reference material, not the new five-minute main presentation.

Main outline approved by the owner on 9 October 2026; individual slide wording still requires review:

1. Title/introduction, 10 seconds.
2. Goals and current scope, 50 seconds. Explain overall three-exercise goal and current curl milestone.
3. Faculty feedback and response, 60 seconds. Use previous collection tool / current coaching output / remaining UI revision as the comparison.
4. Progress: Iteration 2 data to trained curl models, 60 seconds. Include concise diagnostic results with limitations; detailed metrics in backup slides.
5. Progress: integrated Android coaching and verification, 60 seconds. Genuine app evidence and concise integration diagram, leading toward live demo.
6. Remaining work, 60 seconds. Explicit Iteration 4 squat and shoulder-press model training, integration and validation; finish curl UX and broader testing as applicable.

Detailed confusion matrices, full training settings, source evidence and technical Q&A can be backup slides outside the mandatory five-minute explanation. Claims must match the release actually demonstrated. Frontend implementation is paused while this presentation outline/content is being agreed, per owner's explicit sequencing.

## Technical audience

Owner confirms the panel consists of AI and computer-science PhDs. Use technically precise explanations, especially for training and deployment: feature definitions and temporal windows, fitted versus fixed components, session separation, classifier choice, Android inference, agreement/abstention policy, and evidence limitations. Preserve the five-minute structure. Core slides should communicate the mechanism and strongest evidence; full derivations/configuration and detailed matrices remain accessible in backup slides. Avoid replacing methodological detail with generic AI claims, claiming TCN deployment, or treating unit-test/replay success as human-form accuracy.

Slide 1 was locked by the owner after revision. Retain the registered REP-AI title and “FYP-2 Mid Evaluation” only; no Iteration 3 or bicep-curl subtitle on the title slide. The approved opening introduces REP-AI as a mobile coaching system for strength exercises using pose-based biomechanical and temporal motion analysis. Slide 2 was accepted with “Alright now next.” Slide 3 (faculty feedback and response) is the current proposal; its final UI status must match the eventual demonstrated release. Approved content and draft status are recorded in `presentation-approved-and-draft-slides-2026-10-09.md`.

Owner refinement for slide 3: present concrete implemented improvements, without a planned-work label on the feedback slide. Remaining UI work stays on slide 6. The revision does not mean the full redesign or overlay is already delivered. Revised slide 3 was approved with “yes now next.” Slide 4 training/evaluation is the current proposal.

Latest slide 4 layout preference: owner wants the 64% F1 less prominent. Revised proposal moves ALL quantitative legacy results to a readable Appendix A, retains a visible channel-dependent-performance statement and appendix reference on the main slide, and adds real packaged-model evidence. No stronger-only headline metric or changed evaluation number. Slide 4 still awaits approval.
