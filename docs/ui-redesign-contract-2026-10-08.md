# UI redesign checkpoint contract — 8 October 2026

Owner explicitly questions whether the current interface satisfies the panel's usability direction and asks to move gradually toward a stronger app without lowering quality. This supersedes the earlier decision to avoid further frontend work for the mock. v0.9 remains a functional fallback; its readiness did not establish a complete UI redesign or posture overlay.

## Latest owner direction and handoff

The owner asks to avoid excessive instruction before recording. Prioritize the live exercise screen, then the correctly mapped selected-arm overlay and meaningful results. Use a concise preparation step: working arm, optional voice control, short fixed-side-view confirmation and Start; detailed help is optional. Preserve the existing quality/setup gates without adding a long onboarding sequence. Do not remove explicit side-view confirmation or claim automatic view validation.

The four checkpoints and completion conditions are in workspace `outputs/REP-AI-Frontend-Implementation-Plan.md`. Matching 20-slide English/Roman Urdu notes and independently recomputed diagnostic model metrics have been delivered. This documentation checkpoint does not change Android source, model parameters or the v0.9 APK.

## First bounded implementation

Focused live layout and state-specific actions, with concise setup. Prepare, countdown, recording, saving/retry and review must have clear visual states. Preserve the existing camera/capture flow, selected-arm requirement, user-confirmed side view, count-only choice, five-second countdown, voice initialization/sample gates and Finish behavior. During a running set, no visually prominent Next set/start action or editable arm selection. One primary action per stage; reliable disabled, cancelling, saving and retry states. Short setup guidance with accessible detail; do not claim automatic side-view detection.

Next checkpoints: refine live/review layout; implement and validate selected-arm preview coordinate mapping; only then add truthful final-rep highlights. An overlay is not yet implemented. Temporal error assessment cannot be presented as instantaneous frame-level correctness. Display uncertainty and stale tracking honestly.

## Invariants and checks

- Freeze learned parameters, feature extraction, rep detection, return resolver, agreement policy and speech policy during UI changes.
- Keep the same final assessment driving live text, voice and set summary. No invented score or hidden unknown reps.
- Preserve saved recordings/update signing identity. No unnecessary rerecording request.
- Verify relevant UI/lifecycle behavior, source hashes, build/lint and meaningful regressions. Existing 136 tests are a baseline, not proof of a future changed interface.
- Check preview space, 48dp touch targets, scrolling/enlarged text, contrast and explicit state labels. A desktop mockup alone is not an implemented phone UI.
- Use genuine screenshots and source/report evidence for slides. Label rendered report excerpts; never fabricate an original terminal screen or training output.

## Current evidence baseline

Active screen is `ArmCheckActivity` (launcher in manifest). Its `buildUi` uses a vertical native layout and FIT_CENTER `PreviewView` without any overlay. `chooseSetup` and `showSummary` use scrollable AlertDialogs. Selection/controls are gated by recording/countdown/saving/exporting state, but disabled start/Next set remains visible in the live screenshot. Current screenshots are preserved in `outputs/REP-AI-Iteration-3-Evidence` at workspace root; the two new setup/live images are exact embedded images from the supplied FYP2 MID deck's slide 12.

Review: workspace `outputs/REP-AI-Deck-and-UI-Review-2026-10-08.md`. Source deck comparison: `work/presentation-review-2026-10-08/comparison.json`. No APK/source change during the review/evidence checkpoint. First implementation should proceed from this contract, not restart dataset/model research.
