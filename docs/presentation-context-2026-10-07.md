# Previous presentation context and owner direction — 7 October 2026

Replacement guide now prepared at workspace `outputs/REP-AI-Iteration-3-Slide-Replacement-Guide.md`, following the owner's explicit request for the same technical depth and original slide pattern. It covers all 23 source positions with exact on-slide text, image/diagram replacement instructions and separate speaker notes; user will substitute the current app demo on slide 12. All source slides were rendered and visually inspected as well as text/notes extracted. No PPTX, app source, model or APK was changed. Individual Iteration 3 member contributions were requested asynchronously; absent confirmation, slide 22 uses complete module/workstream responsibilities without invented attribution. Slide 21 repurposes the duplicate Work Division page into validation limits/priorities; blank slide 23 stays unused. Full fresh model fitting or phone tests were unnecessary.

Source: `C:\Users\abdul\Downloads\REP-AI                                      Real-Time Exercise Posture Correction                Using Pose-Based Biomechanical and Temporal Motion Analysis (1).pptx`.

Read-only inspection found 23 slides, including a final slide without extracted text, two work-division variants, supporting/Q&A slides and image-based evidence. Original file was not edited. Slide order, text, speaker notes and theme metadata are saved in workspace `work/phone-v09-final-2026-10-07/previous-deck-inventory.json`; readable text is in `previous-deck-text.md`. Text extraction is not a full visual rendering, and embedded screenshot/diagram labels need review when preparing their edits.

## Owner's explicit direction

After the frontend checkpoint, deliver exact content to replace or edit **on each existing page**, specific to the current iteration. Keep the existing theme/design; do not produce a new PPTX unless explicitly requested later. The mock presentation is near. Avoid extra manual verification when existing implementation/evidence is sufficient, and defer remaining nonblocking tests. Do not describe that deferral as completed validation.

## Slide map for the later content task

| Slide | Existing purpose / title | Later content focus |
|---:|---|---|
| 1 | REP-AI title and project/student details | Preserve verified identities and overall project title; identify current iteration/demo scope. |
| 2 | Problem Statement & Motivation | Keep motivation concise; avoid unsupported injury-prevention or market-wide claims. |
| 3 | Proposed Solution / TCN workflow | Show actual camera → pose → selected-arm features/rep lifecycle → trained model + rules → voice/results. |
| 4 | Project Roadmap & Iteration Plan | Explain focused bicep-curl delivery and early mobile integration; separate completed work from future expansion. |
| 5 | Faculty Feedback & Improvements | Map panel advice to integrated phone model, setup/voice guidance and meaningful set summaries. |
| 6 | Iteration 2 — Temporal Dataset Engineering | Change to Iteration 3 model development and mobile coaching integration. |
| 7 | Rep detector stabilization | State reused detector and this iteration's arm/quality/return/Finish reliability work with evidence. |
| 8 | Temporal Biomechanical Feature Engineering | Explain actual two deployed features over a rep and required tracking quality. |
| 9 | Feature interpretation across three exercises | Focus present scope on curl straightening and upper-arm movement; distinguish future exercises. |
| 10 | Structured Dataset Collection Pipeline | Trace original JSON → audit/deduplication → eligible training reps → packaged model. Avoid copying nominal collection targets as measured counts. |
| 11 | Exercise Error Separability Validation | Use actual normal/incomplete/movement development evidence; distinguish counts, flags and unknowns. |
| 12 | Demo video Tool | Mobile coach demonstration flow. Existing embedded media will need content review. |
| 13 | Session Builder logs | Meaningful saved set results plus technical evidence, within existing layout. |
| 14 | Any Questions | Retain if desired. |
| 15 | Why TCN instead of LSTM? | Replace obsolete premise with rationale for the actual lightweight trained classifiers plus rules. |
| 16 | Why not a single frame? | Explain curl motion/return over time without claiming a deployed TCN. |
| 17 | Core research contribution / TCN | Describe implemented dataset-to-phone pipeline, conservative per-issue assessment and evidence-backed integration; do not assert novel TCN results. |
| 18 | Domain expert collaboration | Preserve only verified collaboration; do not invent expert approval. |
| 19 | Diagrams | Update diagram labels to actual architecture; inspect embedded image before specifying image edits. |
| 20 | UI/UX of dataset-generation APK | Current setup, live coaching and meaningful result screens. |
| 21 | Work Division variant A | Do not invent individual attribution for current work. |
| 22 | Work Division variant B | Same attribution constraint; account for duplicate and stale speaker notes. |
| 23 | No extracted text | Determine whether to retain blank/supporting slide when writing the guide. |

This map is preparation, not the requested future final replacement wording. Avoid filling gaps about individual contributions or domain-expert approval from assumptions.

## Claims that must match the implementation

- Iteration 2 JSON files **were used for custom model training**. Current custom models are two binary logistic classifiers trained locally and packaged as JSON weights in the Android APK. They are separate from pretrained MediaPipe pose estimation.
- Current speech and summaries use trained-model/rule agreement. Fixed text-to-speech sentences deliver the result; the trained models do not generate language. The target-eight announcement comes from counting.
- The model-training union uses 400 unique original reps from 50 sessions. Per-issue subsets overlap; they must not be added as independent people or reps. Original physical-arm assignment remains uncertain. There is one known recording participant, so broad accuracy claims are unsupported.
- Rep-wise temporal feature processing is implemented; custom TCN/LSTM training or custom TensorFlow Lite deployment is not the demonstrated model architecture. TCN claims in slides 3/4/15/17 and several speaker notes need correction. This does not imply MediaPipe lacks its own pretrained inference assets.
- Demonstrated scope: one selected arm, stationary side view, two supported checks. No arbitrary-direction detection, all-exercise coverage, personalized coaching, expert-certified safety or population accuracy claim.
- The app has setup guidance, live count, voice/text correction, Finish guidance and per-set results derived from saved assessments. Unassessed reps remain explicit. A posture-color overlay and a browsable workout-history module must not be claimed as implemented merely because older plans mentioned them.
- All six original intended v0.8 condition records are now available, but findings include unknown checks and one final left-range rep cleared after further lowering. Do not label this perfect classification. Latest v0.9 elbow evidence is screenshot-only because its received JSON stream is truncated.

Relevant evidence: `phone-v09-recovered-audit-2026-10-07.md`, prior `phone-six-v08-audit-2026-10-07.md`, `coach-ui-v09-checkpoint-2026-10-07.md`, and `WORK_CHECKPOINT.md`.
