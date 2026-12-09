# Squat movement review and the reference-free model decision

## User decision and depth definition

The user explicitly chose **improving and validating a general model with no reference reps**, rather than saving a personal target. Do not implement the saved-target option unless that decision changes. The user clarified that the target is ordinary squat depth, not extreme maximum depth. The working interpretation is approximately thigh-parallel or lower.

## Why the installed mode asks for two reps

The current squat app uses the trained depth features plus a per-set personal reference. This adaptation was added after the fixed trainer-trained scoring missed some less extreme shallow movements in earlier phone diagnostics. It is not a mathematical requirement of training or repetition counting. It changes the target to depth relative to the user's declared complete reps.

A personal reference cannot be assumed to transfer unchanged to other people, views or camera placements. The user declined a saved personal reference and chose the general-model path.

## Latest ZIP finding

`Downloads/REP_AI_squat_sets.zip` has SHA256 `773ed5447980625de32960039a9956ca7d18ee843aa5f33b53f8bca0c292d822`. It contains ten historical sessions, not ten fresh trials. The newest session is `squat_right_1796724174695_d26f76bc-9c4f-48a7-8ef3-fd826dd0e8cf`, app v0.17, with 648 observations. Five setup motion candidates occurred before references 4 and 5 were accepted. Visual review shows that setup candidate 3 is a stepping/positioning movement, not a squat example.

Eight working movements were counted. Results: shallow reps 1, 3 and 5; reference-depth rep 4; unassessed reps 2, 6, 7 and 8. Several unassessed outcomes arise from leg-measurement quality. The observed working sequence alternates shallower and deeper movements; do not assume the earlier requested four-normal/four-shallow protocol was followed in this recording.

The latest JSON/MP4 and 13-candidate contact sheet are preserved under `work/rep-ai/squat-v18/latest-phone-audit/`. Original recordings and saved results are unchanged.

## Delivered v0.18: movement review

`outputs/REP-AI-v0.18-Squat-Movement-Review.apk` adds the missing Review movement button to the squat summary. It displays the user's real recording and selected-leg landmarks beside an authored squat reference. The rep picker includes the eight working reps; setup attempts are excluded. Saved uncertainty is preserved, and replay does not create new predictions.

The reference follows the saved start → bottom → return phases, so the recorded bottom position and illustrative bottom position occur together. This aligns phases, not joint positions or body proportions. The animation illustrates an approximately horizontal thigh at its bottom; it is not a personalized reconstruction or proof of technique. A left-side replay mirrors the reference illustration. Controls include play/pause/restart, half speed, rep selection and skeleton visibility. Missing video retains a labelled pose fallback.

New core adapter: `SquatMovementReview.kt`. Existing `SquatCoachActivity`, `CurlMovementDialog`, `CurlMovementReview` and bundled review assets gain the squat branch. Curl and shoulder review behavior remains available.

Build and checks: 213 JVM tests passed, zero failures/errors/skips; test APK compiled; lint zero errors (131 warnings). Model/pose assets are byte-identical to v0.17. Existing curl/shoulder browser smoke checks pass. Squat browser tests use the actual compiled native payload and actual phone MP4 through the same local-blob approach. They cover retained uncertainty, working-only picker, overlays, playback/speed, 320/360/720 px layouts, and left-side routing. Reference knee geometry, rigid leg lengths, planted ankles and framing were checked at 121 positions. The phase-aligned video/reference screenshot was visually inspected. Physical-phone execution of this new squat review is still pending.

**This build still uses the existing two-reference scoring flow.** The reference-free candidate is not in the APK. No report edits were made.

## Reference-free investigation

The earlier knee-plus-thigh candidate was checked on the newest recording. Several visually shallow movements remain inside its uncertainty band. A foot-plane normalization hypothesis was also tested: it retained only 45 of the original 91 fitting examples and did not improve the development results, so it was rejected. No foot-based head was deployed.

A separate experimental model was prepared in `ml/data/squat/general-v3-candidate/`, using `ml/tools/train_squat_general_candidate.py`. It contains the original frozen 91 fitting examples plus nine reliable, visually labelled movements from this phone session: six complete-depth and three insufficient-depth examples. Four phone candidates are excluded: one visible step and three with inadequate bottom measurements. Labels come from video review, not previous model predictions; they are depth labels without independent trainer certification.

The new experiment uses bottom-local knee angle and thigh position, weighted standardization and logistic regression. Classes and source domains are balanced by weights, with whole recordings kept together in three-fold development validation. No original validation/test examples are fitted. The phone session is now fitting/development data for this candidate and cannot serve as its independent evaluation. All original trained models and historical results remain frozen.

Measured grouped development matrix is `[[46,5],[5,44]]` over 100 examples, with macro-F1 `0.8999599839935974`. The fixed uncertainty band assesses 76/100 examples, with assessed matrix `[[37,1],[1,37]]`. The candidate narrowly fails the predeclared macro-F1 >= 0.9 development screen and has **not** been deployed. Do not round the result upward to pass it, adjust the score margin to fit this phone session, or present fitting predictions as fresh accuracy. Scalar export checks passed on 1,517 probes (maximum logit difference 3.56e-15).

## Next manual batch

Record four ordinary-camera videos, eight physical reps each:

| Person | Clip | Intended form | Role |
|---|---|---|---|
| Current user | A_Normal_8.mp4 | Approximately thigh-parallel or lower, without extreme depth | Further development/fitting |
| Current user | A_Shallow_8.mp4 | Stop clearly above parallel; moderate shallow squats, not only tiny bends | Further development/fitting |
| Another person | B_Normal_8.mp4 | Same normal-depth target | Keep separate for validation |
| Another person | B_Shallow_8.mp4 | Same shallow-depth definition | Keep separate for validation |

Use a stationary side view, camera around hip height, entire body and feet visible, adequate lighting and a clear leg outline. Use the phone's normal camera, so these clips require no app setup/reference reps. Supply which person appears in each clip; do not call the second person unseen without checking prior participation.

Freeze roles and source hashes on receipt. Do not inspect the held-out person's model scores while fitting or choosing the next candidate. If their labels/recording quality require review, keep that review separate from score-based selection and disclose it. This small batch is the next development step, not sufficient evidence of broad population accuracy.

The eventual direct mode should start at 0/8 after neutral standing readiness, with no depth-reference squats. It must also handle positioning/stepping movements without counting them as squats, retain quality/uncertainty, preserve live feedback and movement review, and pass fresh phone testing before replacing the current mode.
