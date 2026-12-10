Squat learned-depth v6 — development passed; phone audit does not support deployment

Model: candidate-model.json
SHA256: 5d20f6119635a26482783bac975911907e43fe4e37e6b76eb32f12e183d94364
Authoritative development evidence: development-evaluation.json and selection-seal.json.
This candidate has NOT been added to the Android APK.

Purpose: assess squat depth in the existing fixed near-side-view flow without
reference/setup squats. This check does not assess every squat form mistake.
The selected classifier is standardized binary logistic regression, C=16,
using the median projected thigh vertical fraction near the observed rep bottom.
Movement boundaries come from the temporal cycle observer; this is not a TCN.

Quality keeps the existing whole-cycle confidence/fraction/gap gates and requires
at least three reliable bottom observations within +/-200ms, with support gaps
at most200ms. Scores are uncalibrated. <=0.2 means depth reached, >=0.8 means
insufficient depth, and the interior band remains UNKNOWN.

Data roles: the original fitting-only target-aligned subset, reliable historical
phone examples and ALL FOUR earlier WhatsApp recordings are development inputs.
The former B geometric-pilot evaluation clips were explicitly promoted to
development to provide another moderate-shallow recording. They are not an
independent test of v6. Original validation/test files and older model results
were not changed or fitted. Raw videos and prepared data remain local.

Nested whole-recording leave-one-group-out development results:
 92 eligible examples /17 sources; raw matrix [[27,0],[1,64]].
 Raw accuracy98.91%; macro F1 0.9870.
 90 assessed,2 unknown; assessed matrix [[27,0],[0,63]].
 No assessed normal false correction or assessed shallow-to-clear miss.
 Each collection-domain/class passed coverage>=75% and assessed accuracy>=90%.
 The most difficult moderate-shallow group retained6/8 assessments and2 unknowns.
These are assisted-label, explored development results. Participant identity
across historical collections is not fully linked; no unseen-user accuracy claim.

Model selection and standardization run only within each training fold. Six
predeclared feature/regularization candidates were compared. The final fit was
sealed before receiving/scoring the separate new phone set. Never retune this
version against that set or treat fitting predictions as independent accuracy.

32 Python tests passed.1203 arithmetic probes matched actual scikit-learn output
within2.23e-16. An external JVM helper used the existing compiled Android geometry
on all92 fitting inputs: maximum feature delta2.85e-14 and score delta6.25e-17,
with every state matching Python. This establishes arithmetic compatibility,
not APK integration, camera accuracy or an additional accuracy evaluation.

Phone audit: see phone-audit.json. The subsequently supplied complete export
contained a latest v0.25 recording and an earlier v0.24 moderate-depth example.
Owner labels for the newest4/5 were tentative. Seven actual recorded squat
cycles agreed with assisted video review, but the clip also contained a false
setup count, camera repositioning and two unrecorded cycles. The false setup
must not be credited as a successfully classified shallow squat. This is not
a clean prospective eight-physical-rep fixed-view trial or an app accuracy score.

The earlier owner-intended moderate4/5 remain accepted by this candidate, while
the current app accepted4 and left5 unassessed. Their exact anatomical-depth
labels are borderline in the video; these diagnostics still do not support
claiming that the owner's subtler-depth problem is solved. A separate compiled
native replay matched all16 feature/score/state comparisons and the original
counter/speech outputs. Arithmetic correctness does not remove these limits.

Decision: do not deploy or retune this sealed candidate. The later setup-count
fix is a separate application regression change. These recordings are now
explored evidence; do not reuse them as independent performance proof for a
new model or counter developed against them. Report/presentation unchanged.
