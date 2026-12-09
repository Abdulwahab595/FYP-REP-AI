# Depth-development comparison — 6 December 2026

## Status and next physical check

User explicitly requires shallow detection for the presentation. A development-only comparison of three new representations is complete, but no reliable improvement on the uncertain phone case was established. **No replacement model or APK was promoted.** v0.15 remains the installed/delivered build. The next required evidence is one precisely labelled live set, not another approximate mixed set: two normal/reference reps followed by two deliberately clear shallow reps, fixed full-body side view, same facing direction and Right selection as the successful phone test, Finish and export.

Two real trainer example frames are prepared in workspace `work/rep-ai/squat-v2-development-2026-12-06/trainer-reference-vs-clear-shallow.jpg`. The reference example is `Correct__i1__cycle1`; the clear shallow example is `ShallowSquat__S5__cycle5`. Their existing frozen classifier states are reference (score0.0254) and shallow (score0.9671), respectively. These are selected demonstration examples from development data, not independent evaluation or score calibration. They illustrate the pronounced limited-depth range currently represented by the collected labels; they do not resolve subtle/borderline depth errors or validate everyone’s technique.

For the four-rep phone check, desired acceptance is four observed counts, no shallow correction on the two declared normal reps, shallow flags on the two declared clear shallow reps, and a spoken correction when fresh/eligible. The speech cooldown may yield one correction for consecutive shallow reps; summary and exported per-rep decisions are the evidence, not number of utterances. If uncertain or incorrect, inspect the exact data before another change. Do not tell the owner it is ready for demonstration until live positive and negative checks succeed.

## Experiment fixed before fitting

Config `ml/config/squat_depth_v2_development.json` predeclared original frozen91 fitting cycle keys from17 videos, original label exclusions and quality gates, weighted scaling/equal original-recording weight, class-balanced logistic regression C1, original-video grouped3folds with seed20261206, and score margin0.8. No original reserved final-test video or phone label entered fitting/scaling/CV. The original v1 artifact remains SHA256 `60ab40012a9d57e26386e2d9e172807252f16e17a8e5922e22a356cd72bd6d40`.

Primary candidate: two bottom-local features, raw knee-angle median and normalized projected thigh vertical position median within ±200ms of observed flexion peak. Comparators: knee-bottom alone and thigh-bottom alone, against the knee-P10 baseline. At least3 reliable bottom samples and all existing cycle quality conditions remain required. The projected thigh feature is `(knee_y-hip_y)*image_height / projected_femur_length_pixels`; it is image geometry, not an exact anatomical hip crease or universal medical depth target.

Code `ml/tools/explore_squat_depth_v2.py`; geometry properties `ml/tests/test_squat_depth_v2_exploration.py`. Output `ml/data/squat/v2-development/`: development feature audit, model parameters, grouped ablation and subsequent phone diagnostic predictions. All are development investigations, not shipped assets or an independent accuracy claim.

## Results

Raw pooled out-of-fold confusion order is reference/shallow. The mean of fold macro-F1 is also shown so it is not confused with the pooled statistic. All recordings remain one participant; neither statistic establishes cross-person accuracy.

| Representation | Pooled OOF macro-F1 | Unweighted mean fold macro-F1 | Raw matrix | Assessed /91 | Errors among assessed |
| --- | --- | --- | --- | --- | --- |
| Existing knee P10 |0.9780 |0.9385 |[[44,1],[1,45]] |76 |0 |
| Bottom knee median |0.9670 |0.9195 |[[44,1],[2,44]] |74 |0 |
| Bottom thigh position |0.9560 |0.9037 |[[43,2],[2,44]] |76 |1 |
| Bottom knee + thigh |0.9670 |0.9195 |[[44,1],[2,44]] |78 |1 |

The primary candidate passed the broad predeclared development screen but did not establish a practical improvement: on the latest explored phone set, its three eligible predictions remained reference. The thigh-only comparator moved the first two shallower-looking examples to UNKNOWN, not SHALLOW; the final example remained reference. Two previously recorded deep reference reps remained reference in all candidates. Phone labels are uncertain, so no accuracy/recall/F1 is computed for them. No automatic model promotion is justified from those predictions.

Training geometry overlaps: a reference-labelled example (`Correct__i12__cycle8`) has a high thigh feature and a shallow-labelled example (`ShallowSquat__S15__cycle4`) a lower one; candidate decisions contradict those folder labels. Training bottom-frame gallery `work/squat-v2-depth-review-gallery.jpg` was inspected. Camera views and physical depth vary across original recordings. Do not reassign or exclude labels solely to improve a candidate or force the brother’s uncertain examples to be positive. Additional depth-definition review and consistent-view/multiple-person labelled cases may be needed for broader detection.

## Rationale and limits

NSCA describes squat depth using thigh position in its technique guidance: https://www.nsca.com/education/articles/kinetic-select/anaerobic-and-muscle-endurance-development/ . NASM also discusses how anatomy, goals and mobility influence depth: https://www.nasm.org/resource-center/blog/training/biomechanics-of-the-squat . These support investigating more than knee angle; they do not validate a specific 2D threshold or this classifier’s decisions.

The new features are sensitive to camera view, pitch, pose errors and the distinction between joint landmarks and body surfaces. Existing confidence values are not clinical confidence. The phone examples are already explored development/failure-analysis evidence. Preserve v1, all original files and its test report; no generalization claim or new polished accuracy number is warranted.

Receipts and examples: `work/rep-ai/squat-v2-development-2026-12-06/comparison-receipt.json`; earlier raw probe `work/squat-v2-hip-feature-probe.json`; reviewed cases JSON/gallery; original phone audit in `docs/squat-mixed-depth-phone-audit-2026-12-06.md`. The model feature investigation and deliberately labelled live positive check take priority over frontend polishing. Selected-leg/full-frame readiness UX remains a separate open task.
