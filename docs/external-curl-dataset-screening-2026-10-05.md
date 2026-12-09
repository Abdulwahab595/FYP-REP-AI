# External curl dataset: initial screening — 5 October 2026

User supplied https://www.kaggle.com/datasets/hasyimabdillah/workoutfitness-video/data after asking whether additional correct-form, two-arm data could benefit the coach. This is a candidate-source review, not approval of its clips as training examples. No training or APK changes were made.

## Directly observed on the original Kaggle page

- Title: Workout/Exercises Video, author Hasyim Abdillah.
- Description labels videos by exercise folder; videos are MP4, with varied resolution and duration, and the author states each contains at least one rep.
- Stated sources: mostly YouTube, plus recordings by the author and friends.
- Data Explorer reports 652 files, 4.9 GB overall, and 62 files in `barbell biceps curl`.
- `hammer curl` is a separate folder; do not silently merge its exercise variant into the current target.
- Listed license: CC BY-NC-SA 4.0. This records the listing, not independent source-rights verification.
- The description does not certify all repetitions as correct form or document per-rep elbow-movement/incomplete-extension labels.
- Preview frame for `barbell biceps curl_1.mp4` shows a two-arm barbell curl from an oblique/frontal viewpoint. This is an observed frame, not a completed full-motion review. Do not generalize its view to all 62 files.
- A second preview, `barbell biceps curl_10.mp4`, also shows an oblique view, with tighter framing and similar gym/athlete appearance. Source relationship and identity are not verified; full-motion and duplicate review are still needed.

The 62 files are not evidence of 62 people, 62 independent source recordings, or 62 reviewed correct reps. No full inventory, source-duplicate audit, individual identities, rep annotation or pose extraction has been completed. The browser displayed the original page and file preview successfully; text-only retrieval initially returned no page content.

## Provisional decision

Retain as a supplementary candidate. Its useful role could be reviewed normal-motion examples from additional people, and independent checks for unnecessary warnings on compatible clips. That benefit is conditional on camera angle, visible joints, exercise variant, tracking quality and reviewed form. Correct-form status must not be inferred solely from the folder name or professional appearance.

Use the same pose/measurement pipeline as the app on any admitted videos. A visible arm from a two-arm recording can be analyzed separately, but this does not establish transfer from barbell to single-arm dumbbell curls. Neither synthesize an opposite arm nor force frontal measurements to meet side-view thresholds. Group repetitions, both arms, duplicates and clips from the same source/person when separating development and evaluation; do not count near-duplicates as independent evaluation.

Do not assemble a dataset in which all correct examples come from public gym/barbell clips and all errors come from the owner's phone: an apparent classifier may distinguish source/view/equipment rather than form. Any use must check that concern explicitly. Clips used to select settings become development material, not untouched final validation.

This source does not solve the Iteration 2 JSON arm-provenance, missing quality evidence or measurement-compatibility issues. Preserve the original-data eligibility checkpoint and train/evaluate only justified inputs. Current mobile feedback remains provisional rules with pretrained pose estimation; no custom form classifier is trained.

## Next bounded work

1. Complete the pending five-normal-curl v0.5 phone false-warning check.
2. Determine a defensible original-JSON training subset/input contract.
3. If using this supplementary source, inspect a small curl-only sample before downloading or processing the whole dataset; record view, exercise variant, review status, source grouping and tracking eligibility.

A representative subset can later be processed if appropriate. No full dataset download is necessary for the present screening decision.
