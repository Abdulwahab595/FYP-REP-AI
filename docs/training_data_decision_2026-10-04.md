# Legacy recording evidence — 4 October 2026

Owner confirmation: only JSON files were saved by the original dataset collection app. No source videos are available for those sessions.

JSON is a suitable training-data format. The unresolved issues are the original recordings' unknown working arm, absent joint-visibility evidence, unreviewed session-level form labels, and different angle definitions from the current app. Absence of video alone does not make a dataset unusable.

Decision for this checkpoint:

- Preserve the original files and frozen preparation snapshot unchanged. The existing `training_ready: false` feature contract remains in force.
- Keep the 62 candidate curl sessions / 496 reps available for audit and explicitly provisional experiments. Do not describe them as verified active-arm training data or independent validation of the final coach.
- Do not infer the physical working arm from whichever estimated trace moves more, fabricate the opposite arm, or reinterpret an intended class as a reviewed per-rep label.
- Video-based recovery of old session provenance is unavailable. Any future admission of a legacy session needs documented evidence, rather than an assumed side assignment. These findings do not prove every legacy example is bad or require deleting the dataset.
- The newer phone checks establish counting/tracking observations. Their `normal_test_unverified` labels do not establish correct-form ground truth.

Next bounded implementation step: add an explicit intended-form selector to diagnostic capture (normal attempt, partial-range attempt, elbow-movement attempt), while retaining working-arm selection and recording side-view metadata. Keep intended label and review status separate; review is required before treating a recording as an approved training example. The review method and controlled recording instructions must be agreed before collecting a labelled pilot.

This checkpoint records an evidence decision only. No app code, trained model, original recording, or frozen training manifest was changed.
