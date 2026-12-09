# Curl video review checkpoint — completed 5 October 2026

The owner confirmed that all three development clips use the right arm. The incomplete-range condition means incomplete extension (not fully straightening on the lowering phase); the elbow-moving condition means the elbow moves from its position. The confirmation is saved in `development_video_owner_confirmation.json` and does not assign sides to old JSON recordings.

## Completed evidence review

- Reviewed 24 detected cycles using six upright sheets containing 96 sampled frame cells: start, flexion peak, maximum projected shoulder angle, and return. This was an assistant review of selected frames, not an exhaustive, blinded or expert-labelled video evaluation.
- Cross-checked saved measurements, tracking, return endpoints and old-counter completion timing. Reused the existing extraction and replay outputs; no new pose inference or threshold fitting was needed.
- Correct-clip sampled returns are near straight; incomplete-extension returns are visibly bent; elbow-moving samples show upper-arm advance/lift. Body-view changes in the range and elbow-moving clips remain a confound for projected measurements.
- All three clips contain eight detected cycles with sampled visual support. Exact physical counts were not separately stated numerically in the owner's clarification. These are development examples, not a held-out accuracy test.

## Findings that affect implementation

1. **The old counter merges early short curls.** In the incomplete-extension clip its first active period starts at 3.8 s and completes at 17.899 s, after the third observed flexion peak. Cycles 1 and 2 have no separate count. The active period also overlaps the beginning of observer interval 4 because completion is delayed; interval overlap alone must not assign rep identity. Total counts remain old counter 6 versus observer 8.
2. **Judge the return, not the largest angle anywhere in the rep.** The first incomplete-extension cycle starts near straight but returns bent. A whole-cycle maximum can conceal that error.
3. **A pause is not necessarily the final return.** In incomplete-extension cycle 4 the observer marks a stable endpoint at 21.899 s (raw elbow angle about 116.4 degrees), but further lowering reaches about 135.8 degrees by 22.999 s before the next curl. A correction issued at the early plateau could be premature. Keep the return assessment provisional until further movement resolves it; do not merely increase one fixed pause threshold to fit this clip.
4. **Tracking confidence does not prove a valid view.** Selected joints pass the existing quality gate in these recordings, yet body turns are visible. Shoulder-relative/torso-scaled geometry helps with image translation and scale but does not remove 3D view changes.

The observed filtered return endpoints span approximately 169.6–175.1 degrees in the correct clip, 115.6–140.7 in the incomplete-extension clip, and 167.0–174.7 in the elbow-moving clip. These are measurements of provisional cycle boundaries, not universal exercise limits. The cycle-4 pause particularly limits interpretation of the lowest value.

## Decision and exact next bounded task

The first two targeted feedback conditions remain **incomplete extension** and **excess upper-arm/elbow movement**. Evaluate them separately; absence of those two flags must not be presented as overall perfect form. Incomplete flexion is a different condition and has not been verified by this new range clip.

Before implementing form messages, add and test a **pending return assessment** around the observer. Retain the observed return while a user pauses and continues lowering; resolve it when the next curl establishes the final return or the set ends with sufficient evidence. Keep movement counts separate from form decisions. Tracking loss, unresolved final movement, invalid view or an unfinished Stop must produce an unavailable/unknown assessment, not a guessed correction or invented count. Account for the eighth rep before changing the app's automatic stop behavior.

Acceptance for that small task: cover the real cycle-4 pause, a pause followed by full extension, continuous curls, the last rep, Stop during an unfinished movement, and tracking loss. Preserve the prior four-phone-session counter replay. Do not start Android UI integration in the same task.

No numeric coaching thresholds, custom classifier, APK or live-feedback release was produced in this review checkpoint. The previous 53 passing logic tests remain the last code validation; this review did not modify app logic.

Evidence: `curl-cycle-visual-review.json`, `curl-cycle-numeric-audit.json`, `curl-video-checkpoint.json`; contact sheets and exact frame index remain in workspace `work/curl-cycle-review`.
