Squat learned-depth v5 — retained experiment, DO NOT DEPLOY

The original aggregate development screen passed, but a separate domain audit
rejected replacement of the working coach. Overall nested recording-disjoint
accuracy was 94.74%, macro F1 0.9342. Those aggregates hid the moderate-shallow
source:2/8 SHALLOW,4/8 UNKNOWN and2/8 incorrectly REFERENCE_DEPTH when that
recording was held out. Domain coverage was below the required75%.

candidate-model.json, development-evaluation.json and selection-seal.json remain
unchanged. The model's aggregate-screen status is not deployment approval.
See deployment-audit.json for the stricter no-deployment decision.
The B recording pair was never scored by this learned v5 candidate.

Original target-aligned preparation retained only clearly compatible intended
labels.38 older normal-labelled fitting examples were excluded as ambiguous
for the new absolute-depth target; their original files/labels are unchanged.
Two older phone examples failed the restored whole-cycle quality gates.
No pseudo-labels or generated angle sequences were used.

An initial evaluation-file write failed on a NumPy integer JSON type. The fix
casts count fields to ordinary integers. The fitted model bytes were identical
before/after that serialization-only correction; no features or margins changed.

Version6 adds the already explored B clips to DEVELOPMENT, records that role
change explicitly, and adds domain/class screening inside candidate selection.
Those clips must never be called an independent test of version6.
New phone data must remain outside fitting and selection for validation.

No v5 model asset or scoring path was added to the Android app.
