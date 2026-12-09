TRAINED SHOULDER-PRESS EXTENSION MODEL

Target: incomplete overhead extension during a bilateral front-view press.
This is a newly trained model from real video-derived JSON, not a hand-written
angle threshold and not a model for uneven press or every shoulder-press error.

Model: weighted, standardized binary logistic regression.
Input: P90 of the average left/right elbow angle over a completed observed rep.
Angles use pixel-aspect-correct image geometry. The percentile method is linear.
Higher learned error scores correspond to less overhead extension.
The score is not a calibrated probability or universal anatomical recommendation.

Six predeclared compact candidates were compared on the fixed training and
validation groups. All had perfect validation and training grouped-CV metrics.
The fixed tie rule selected the one-feature average-extension logistic model.
It was then fitted on 178 eligible reps from 22 training/validation recordings.
No reserved test recording was used in parameter fitting or model selection.

Reserved-recording results:
6 recordings, one performer; 49 observed candidate movements.
48 eligible examples: 25 intended correct and 23 intended incomplete extension.
Confusion matrix rows=intended labels, columns=predictions: [[25,0],[0,23]].
Accuracy, incomplete-class precision/recall/F1, and macro-F1 are 100% on these
48 eligible examples. One fast final candidate remains excluded by annotation
quality checks, not labelled correct. Fixed score-margin assessment covers
48/49 observed candidates (97.96%) in this prepared-data check.

These are recording-disjoint development results from the same performer.
All source clips were reviewed during data-quality preparation. This is not a
blind new-user test, live-camera accuracy or full application validation.
Fresh phone, new-person, milder-error and mixed-set checks are still required.

Files:
shoulder_extension_model_v1.json: portable trained scaling/weights/intercept.
comparison.json / comparison.csv: all six candidates and grouped fold results.
selection-seal.json: frozen inputs and selected model before test evaluation.
test-evaluation.json / test-predictions.csv: measured outputs and exclusions.
confusion-matrix.png: correctly scoped evidence figure.
model-response.png: learned feature/score interpretation.
portable-scoring-fixtures.json: reference values for later Kotlin arithmetic.
training-delivery-receipt.json: hashes, software checks and verification.

Reproduction commands from the ml directory:
python tools/train_shoulder_extension.py compare
python tools/train_shoulder_extension.py evaluate
Existing sealed outputs are preserved. Changed experiments require a new version.

The model is currently in the ML project folder, not installed in the APK.
Next: implement/test motion-cycle counting that includes partial presses, port
the same measurements and scoring to Android, then connect voice/set/review UI.
Existing curl/squat models and the report were not modified.
