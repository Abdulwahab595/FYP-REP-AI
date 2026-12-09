Shoulder uneven press v1 — model and audit artifacts

Authoritative model: shoulder_uneven_model_v1.json
SHA256: c80be3d28dd31c9ae01b2216df49a0b12b313c7e711853bb32231f7f56088741
Current evidence: comparison-audited.json, selection-seal-audited.json,
test-evaluation-verified.json, evaluation-correction.json.

The original comparison.json, selection-seal.json and test-evaluation.json
are retained historical audit records. Their original margin labels and
validation coverage are superseded. An extension-specific helper previously
counted UNKNOWN cases as assessed; corrected validation coverage is 35/40.
Original weights, thresholds, splits, candidate selection and raw predictions
are unchanged. Reserved data have already been explored; do not call a rerun
a fresh holdout or retune this version against those results.

Inputs are real paired pose measurements from approved completed movements.
Whole source recordings remain together. Standardization and weighting are
fitted on training rows, followed by the sealed train+validation refit.
The model's single feature is linear P90 of simultaneous absolute left/right
elbow-angle differences in degrees, over the completed cycle.
See config/shoulder_uneven_v1.json and tools/train_shoulder_uneven.py.

The controlled reserved matrix is [[24,0],[0,13]], with no unknown results.
This is a one-performer recording-disjoint development assessment, not a
new-user or live-camera accuracy claim. The phone validation remains pending.

Android pins the exported bytes, matches feature math and preserves a 0.2–0.8
interior uncertainty band. The sigmoid is an uncalibrated error score.
Uneven press is independent of incomplete upward extension; both may occur.
No independently labelled timing-only error performance is claimed.

Raw videos, pose caches and prepared datasets are intentionally not published.
Inference-only fixtures and software tests are included with Android/ML code.
