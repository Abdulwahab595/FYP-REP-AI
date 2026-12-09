# Issue-specific model candidate — 6 October 2026

**Two small classifiers have now been trained on the Iteration 2 JSON and exported for the next Android implementation step.** On the already examined phone recordings, the extension candidate identifies all five intended incomplete-extension reps (the previous sequence variants identified two). Both new checks produce no flags for the six intended normal curls. The movement candidate identifies all four elbow-moving reps that pass its own tracking screen; rep five stays unassessed. This is development evidence, not new independent validation or a model already installed in the app.

## Why the representation changed

The saved diagnosis reproduces the previous models without refitting and decomposes their exact scores. Shoulder-angle values were pulling extension predictions toward other labels; time position and curl depth also differed from the old training traces. See `phone-transfer-diagnosis-2026-10-06.md`. We therefore tested one fixed alternative with separate error outputs and measurements directly relevant to each error. No parameter search followed its results.

- Extension uses the 90th percentile of selected elbow angles after the minimum-angle position, through the observed return. It excludes the starting posture and needs at least three interpolated return positions. It does not use shoulder angle or how far the arm curled upward as predictive features.
- Upper-arm movement uses selected shoulder-angle P90 minus P10 over the rep. A fixed shoulder-angle offset does not change this feature. Wrist estimates are not required for this head.

The input remains the recorded normalized-angle convention, a causal five-observation mean for new recordings, and 32 elapsed-time interpolation positions. These learned values must **not** be substituted directly into the app's pixel-angle rules. Android preprocessing parity is still required.

## How Iteration 2 contributes

| Learned check | Original training reps | Stored-channel views | Total sample weight | Stored targets used |
|---|---:|---:|---:|---|
| Incomplete extension | 272 | 544 | 272 | 152 correct, 120 partial range |
| Upper-arm movement | 280 | 560 | 280 | 152 correct, 128 elbow moving |

The heads share the same 152 correct reps; their union is **400 original reps from 50 sessions**, not 552 different reps. Each original repetition contributes two recorded channel views at half weight. They remain correlated weak supervision; we have not established which old channel was the physical working arm. No synthetic opposite arm was created.

Each head fits its own weighted StandardScaler and balanced binary LogisticRegression (C=1, seed=17). Means, scales, coefficients and intercepts come from the training partition only. The other error label is excluded from a head's training; it is not automatically declared a verified negative for that error. No phone or supplied-video examples were included in fitting. Zero logit is the fixed diagnostic binary boundary; scores are not calibrated confidence.

Exported parameters:

| Check | Feature mean | Feature scale | Coefficient | Intercept | Zero-logit feature value |
|---|---:|---:|---:|---:|---:|
| Extension | 141.01660661 | 13.28792250 | -2.81538028 | -0.29840579 | 139.60820256 |
| Upper-arm movement | 14.76506012 | 11.33859558 | 2.20593394 | 0.24368627 | 13.51250217 |

Full precision is in the JSON exports. The signs match the declared directions: less return extension raises the extension score; more shoulder-angle motion raises the movement score. The zero-logit values are learned boundaries in these research features, **not anatomical recommendations**.

## Results and limits

The reserved old sessions were already explored in earlier work. Each head's evaluation includes 32 stored-correct and 32 stored-error reps, seen through both saved channels:

| Check / saved channel | Correct-label reps predicted negative /32 | Error-label reps predicted positive /32 |
|---|---:|---:|
| Extension / left | 31 | 30 |
| Extension / right | 32 | 30 |
| Movement / left | 30 | 16 |
| Movement / right | 28 | 32 |

The movement head remains sensitive to old saved-channel differences, particularly the left channel's error labels. This is an unresolved weakness. These columns do not establish actual left-arm versus right-arm accuracy, because the old physical working arms are unknown. None of these counts is a new-person accuracy claim.

| Existing development recording | Extension prediction | Upper-arm prediction |
|---|---|---|
| Six normal phone curls | Six negative; all pass screen | Six negative; all pass screen |
| Five incomplete-extension phone curls | Five positive; all pass screen | Five negative, but no independently verified negative target |
| Five elbow-moving phone curls | No screened extension outputs due wrist confidence | Four screened positives; fifth unassessed due elbow confidence |
| Correct video | Eight screened negatives | Eight screened negatives |
| Incomplete-range video | Seven forced positives; four pass view screen; eighth unresolved | Seven forced negatives; four pass view screen; no negative ground-truth claim |
| Elbow-moving video | No screened output | Eight forced positives; none pass recorded view screen |

Both heads preserve the earlier view cautions and return exclusions. Required joints must have visibility/presence >=0.8 and finite in-frame coordinates, including observations used for smoothing history; gaps over 500 ms fail the research screen. Extension needs shoulder/elbow/wrist; movement needs shoulder/elbow/hip. These screens do not replace all app safeguards or verify side view automatically. A negative learned score means only that this particular learned signal was not present; it does not establish overall correct form.

## Verification and saved work

All **65 Python tests pass**. New tests check return-only extension, shoulder-offset invariance, each issue's independent input/landmark requirements, missing/invalid inputs, history quality, unresolved windows, side identity and smoothing parity. Separate extraction implementations agree on all 39 resolved development cycles for both heads. Exported scalar scores and labels match the estimator across 711 extension and 727 movement evaluations, including training/evaluation channel views and development cycles; these counts are parity checks, not independent samples.

Files:

- Frozen experiment: `ml/config/issue_feature_probe_v1.json` (saved before fitting).
- Feature source: `ml/src/repai_curl/issue_features.py`.
- Training/replay: `ml/tools/probe_issue_features.py`.
- Model parameters, exact fit/evaluation membership, full per-rep results: `ml/data/development/issue-feature-probe-v1/`.
- Integrity/test/backup record: `docs/issue-model-training-validation-2026-10-06.json`.
- Workspace backup: `work/issue-feature-probe-v1-checkpoint.zip`.

From `ml`, reproduce the diagnosis with `python tools/diagnose_phone_transfer.py`, the fixed experiment with `python tools/probe_issue_features.py`, and tests with `python -m pytest -q`. Re-running is unnecessary to resume unless source or evidence changes. Earlier failed model reports remain intact. Original files and current Android source/APK are unchanged.

## Next bounded checkpoint

Port the exact learned features and exported arithmetic to Android, first with offline parity and replay tests against the saved Python evidence. Keep each issue's tracking/view/return uncertainty explicit. Start with logging learned results alongside the existing coach, then define a conservative combination in which model disagreement cannot produce a confident corrective statement. Freeze the implementation before a fresh stationary-phone test, including the left arm because current coaching development evidence is right-arm only. This is authorized project work; there is no need for another permission question. No recording or installation is needed until a tested APK is available.

For the panel, the present accurate statement is: Iteration 2 data has been used to train and compare models and to learn two error-specific decision functions. The current phone coach is still the v0.5 rule-based build. Integrating and freshly validating the trained candidate is the next stage. Do not claim a universal accuracy percentage, a deep neural network, or that the trained model is already giving phone advice.
