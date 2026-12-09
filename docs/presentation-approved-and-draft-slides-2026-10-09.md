# Committee presentation — approved content and current draft

The six-slide outline is approved. Approve each slide individually. Keep this record current; older bilingual 20-slide notes are reference material only.

## Slide 1 — LOCKED by owner

### On-slide text

REP-AI

Real-Time Exercise Posture Correction
Using Pose-Based Biomechanical and Temporal Motion Analysis

FYP-2 Mid Evaluation

Abdul Wahab — 22i-1714
Shafiq Ullah Khan — 22i-2556

Supervisor: Dr Muhammad Rizwan
Co-Supervisor: Mr Mohsin Khan

FAST-NUCES, Islamabad
2026

### Approved English opening

Assalam-o-Alaikum. Our project is REP-AI, a mobile coaching system for strength exercises that uses pose-based biomechanical and temporal motion analysis to identify form errors and provide corrective feedback.

### Approved Roman Urdu opening

Assalam-o-Alaikum. Hamara project REP-AI hai. Yeh strength exercises ke liye mobile coaching system hai, jo pose-based biomechanical aur temporal motion analysis se form errors identify karta hai aur corrective feedback deta hai.

Owner explicitly removed the Iteration 3 subtitle and bicep-curl subtitle from slide 1. Introduce the overall project first. The approved opening will take longer than the outline's initial 10-second estimate; rehearse slides 1 and 2 together within the one-minute overview allocation.

## Slide 2 — APPROVED by owner ("Alright now next")

### On-slide text

Project Objectives and Scope

- Estimate body pose and extract temporal joint-angle features.
- Learn exercise-specific form-error patterns from recorded data.
- Deliver live repetition counting, corrective guidance and interpretable set feedback on Android.

Overall scope: Bicep curls, squats and shoulder press.

Current milestone: Bicep-curl coaching for incomplete extension and upper-arm movement.

### Approved English explanation

REP-AI aims to analyse strength-exercise form using body landmarks and joint-angle measurements across a repetition. Our full scope covers bicep curls, squats and shoulder press. The objective is to learn exercise-specific error patterns from recorded data and convert the assessment into useful mobile coaching. For this evaluation, we demonstrate the bicep-curl pipeline: live rep counting and feedback for incomplete extension and excessive upper-arm movement, using one selected arm from a fixed side view. Squat and shoulder-press training and integration are scheduled for Iteration 4.

### Approved Roman Urdu explanation

REP-AI ka objective strength exercises ki form ko body landmarks aur poori rep ke joint-angle measurements se analyse karna hai. Overall scope mein bicep curls, squats aur shoulder press hain. Recorded data se exercise-specific error patterns learn karke unka assessment useful mobile coaching mein convert karna hai. Is evaluation mein hum bicep-curl pipeline demonstrate kar rahe hain: live rep count, incomplete extension aur upper-arm movement ki feedback, ek selected arm aur fixed side view ke saath. Squats aur shoulder press ki training aur integration Iteration 4 mein hogi.

### Layout and timing

Use the existing theme. Main area: three objective bullets. Small separate scope area: overall exercises and current milestone. Preserve readable type and space; avoid an extra dense architecture diagram on this slide. Target roughly 40–45 seconds, rehearsed together with the locked opening to fit one minute. Architecture, training details and metrics follow in the progress slides.

## Slide 3 — APPROVED by owner ("yes now next")

### On-slide text

Faculty Feedback and Our Response

Previous app: Exercise selection and JSON feature collection.

| Faculty feedback | Improvements implemented |
|---|---|
| Integrate modules and present JSON meaningfully | Integrated on-device analysis and coaching. Set summaries show rep counts, form flags and unassessed checks. |
| Guide the user during exercise | Live repetition counting and spoken corrections based on model–rule agreement. |
| Improve the interface and ease of use | Introduced a focused curl workflow with working-arm selection, live rep display, structured results and next-set advice. |

### Approved English explanation

The faculty asked us to make the implemented modules meaningful for the end user. Our earlier app focused on exercise selection and JSON data collection. In this iteration, we integrated pose processing, trained issue classifiers and biomechanical checks into the Android coaching workflow. The same final assessments drive spoken corrections and structured set results. The user now sees live repetitions, issue-specific feedback and a next-set recommendation. Results also distinguish assessed repetitions from uncertain checks. We introduced working-arm selection and a focused curl workflow, connecting the technical measurements to guidance the person can use during and after the set.

### Approved Roman Urdu explanation

Faculty ka feedback tha ke implemented modules end user ke liye meaningful hone chahiye. Pehle app ka focus exercise selection aur JSON data collection tha. Is iteration mein humne pose processing, trained issue classifiers aur biomechanical checks ko Android coaching workflow mein integrate kiya. Same final assessments se spoken corrections aur structured set results aate hain. User ko ab live reps, specific form feedback aur next set ke liye recommendation milti hai. Results mein assessed reps aur uncertain checks alag dikhte hain. Working-arm selection aur focused curl workflow ke zariye technical measurements ko aisi guidance mein convert kiya hai jo user set ke dauran aur uske baad use kar sakta hai.

### Layout and timing

Use a two-column feedback/implemented-improvement comparison, three rows, and the short previous-app baseline above it. Target roughly 50–60 seconds. Owner requests that this slide should not look incomplete: lead with concrete implemented improvements, without a planned-work label here. Remaining frontend work belongs on slide 6 and remains pending. Faculty accepted progress and requested improvements; do not imply rejection of all previous deliverables. Voice OR posture marking was requested. Do not claim a complete redesign or overlay without verified implementation. This wording describes v0.9. Reserve app evidence for slide 5.

## Latest opening-structure change — owner requested four slides before faculty feedback

Owner subsequently authorized creating the exact four opening slides in Gremio, with the original FAST logo. Delivered editable `outputs/REP-AI-Gremio-Opening/REP-AI-Opening-Slides-1-4.pptx` (SHA-256 `4d2a19ce15e63da5b5e89346ef4afcbab76e4e582fc6004ab3d581df5d95abfe`). Original Gremio source 1 / 6 / 8 reused, with source 6 duplicated for the four-stage roadmap. Source files unchanged. Four slides only; original university logo bytes embedded; all content and process diagram editable. Template credit is a footer on slide 4. Output rendered/reimported and inspected, direct supplied validators passed. Owner review of final visual layout is pending; do not treat delivery as approval of subsequent slides.

Owner supplied four screenshots and explicitly requests replacing the former two opening slides with: (1) title, (2) problem statement and motivation, (3) REP-AI proposed solution, (4) project roadmap and iteration plan. First provide clear content only; owner will direct design afterwards. Gremio remains selected; screenshot white/grey styling is content reference, not a switch of template. Faculty feedback now follows these four, becoming slide 5; previous approved training/evidence slide moves later. Existing earlier slide approvals remain historical and opening content is superseded by this request. Do not silently maintain the former six-slide count. Preserve committee timing: these four opening slides collectively around one minute; main slides become eight if remaining three progress/remaining-work topics stay unchanged.

Correct actual model is two issue-specific class-balanced logistic-regression classifiers on temporal joint-angle features, with runtime quality checks and biomechanical agreement. No TCN training or deployment claim. Roadmap must reflect mobile curl integration already in Iteration 3 and squats/shoulder-press training plus mobile coaching in Iteration 4. Avoid unsupported blanket claims about all/most fitness apps, proven injury prevention, all exercise mistakes or completed multi-exercise coaching. Content wording proposed in response; not approved or implemented in a PPTX yet.

## Current template choice — Gremio / Blue Professional

Owner explicitly replaced Surrey with `C:/Users/abdul/Downloads/Gremio · SlidesCarnival.pptx`. This is now the chosen design reference. Source has 40 slides, 9144000×5143500 EMU (16:9). Source text inspected; original slides 1, 6, 8 and 13 rendered and visually inspected. Source is unchanged.

Recommend original template slides **1, 6, 13, 8**, in presentation order, for approved title / objectives / faculty feedback / training-and-evidence slides. Slide 13 table will use two columns, a header and three feedback-response rows. Slide 8 will contain training details left and actual model evidence right, with readability checked during adaptation. Gremio source 25 is Credits (not Surrey 24); retain outside timed main slides. Only layout selection requested so far; no new PPTX or source edits. Design slide 1 first after owner aligns the selected layouts.

## Superseded Surrey template recommendation (historical)

Owner downloaded `C:/Users/abdul/Downloads/Surrey · SlidesCarnival.pptx` and requests layout selection for approved slides 1–4 before designing each individually. Source has 39 slides, 9144000×5143500 EMU (16:9). Source text inspected and slides rendered read-only; selected layouts 1, 6, 8, 9 and 13 visually inspected. No source deck edits.

Recommended original template slide numbers, in final presentation order: **1, 6, 13, 8**.

- REP-AI title: source 1, "This is Your Presentation Title". Retain diagonal blue/green cover design; replace unrelated wind-turbine photo when designing.
- Objectives and scope: source 6, "This is a slide title". Full-width text layout for three approved objectives with compact scope/current-milestone area.
- Faculty feedback and response: source 13, "And tables to compare data". Adapt table to two columns and three feedback/response rows; preserve alignment.
- Iteration 2 data to trained curl models: source 8, "You can also split your content". Training/data/features left, actual packaged-model evidence right; adjust column widths for readable evidence.

Keep original template available, duplicate selected slides into a working copy, retain required attribution from source 24 outside timed main slides. Approved substantive content and speaking lines remain unchanged. Do not design all four at once; start slide 1 after mapping confirmation. Source 20 mobile mockup is available for later slide 5, not selected or approved yet.

## Slide 4 — APPROVED by owner (confirmed four slides and corresponding speaking lines)

Single-slide layout delivered: workspace `outputs/REP-AI-Slide-4-Review/REP-AI-Slide-4-Training-Evidence.pptx`, with `REP-AI-Slide-4-Preview.png`. Preserves original white/Arial theme and 960×540 canvas. Right-side selected JSON fields are editable native text read directly from the real packaged model asset, without fabricated terminal UI. Source PPTX and app/model unchanged. Owner subsequently confirmed slides 1–4 and corresponding speaking lines; now requests conceptual teaching for slide 4 before proceeding.

### Owner layout preference

Owner does not want the 64% F1 to be prominent. Move the complete quantitative evaluation table to a clearly labelled backup slide, rather than removing only the weak cell or displaying only stronger scores. Main slide focuses on training and deployment evidence, acknowledges channel-dependent legacy evaluation and points to Appendix A. All four results remain available at readable size; no model numbers or original reports change.

### On-slide text

Iteration 2 Data to Trained Curl Models

**Parameter fitting:** 50 sessions / 400 original reps
**Legacy evaluation:** 12 separate sessions / 96 original reps

**Model training**

- Weighted standardization and class-balanced logistic regression.
- Incomplete extension: return-phase elbow-angle P90.
- Upper-arm movement: shoulder-angle P90 − P10 across the rep.

**Android deployment**

Training-fitted scaler, coefficients and intercepts packaged for local inference.

**Evidence panel caption:** Exported model parameters packaged in the Android app.

Legacy evaluation shows channel-dependent performance on previously explored, same-person data. Full metrics and confusion matrices: Appendix A.

### Evidence/layout

Top: compact fitting/evaluation counts. Left: method and two features. Right: a readable selected-field excerpt from the real Android model asset, with its source identified. The existing source/report excerpt `outputs/REP-AI-Iteration-3-Evidence/02-model-and-runtime.png` is usable reference material but should not be shrunk in full onto the slide. It is not an original terminal screenshot. Actual asset: `android/app/src/main/assets/curl_issue_models_v1.json`. Original metadata remains research provenance; current runtime is governed separately by model/rule agreement. Do not imply that the asset itself demonstrates accuracy. Keep bottom evaluation statement readable, without an overall accuracy claim.

### Proposed English explanation

We used our Iteration 2 JSON to train two error-specific logistic classifiers on 400 original repetitions. We separated complete recording sessions for evaluation, reducing overlap from the same recording. For incomplete extension, we measure elbow-angle P90 during the return phase, because bending the elbow is normal while lifting. For upper-arm movement, shoulder-angle P90 minus P10 measures variation across the repetition. The scaler is fitted only on training data. On the right, these are actual learned parameters: the negative extension coefficient means less straightening raises the error score; the positive movement coefficient means more variation raises it. These parameters run locally on Android. Legacy evaluation is previously explored, same-person data with channel-dependent performance; the complete metrics belong in Appendix A.

### Proposed Roman Urdu explanation

Humne Iteration 2 ki JSON se 400 original reps par do error-specific logistic classifiers train kiye. Evaluation ke liye poore recording sessions alag rakhe, taake same recording ka overlap kam ho. Incomplete extension ke liye return phase ka elbow-angle P90 liya, kyun ke weight uthate waqt elbow bend hona normal hai. Upper-arm movement ke liye shoulder-angle P90 minus P10 liya, jo poori rep mein angle ki variation measure karta hai. Scaler sirf training data par fit hota hai. Right side par actual learned parameters hain: negative extension coefficient ka matlab kam straightening par error score barhta hai; positive movement coefficient mein zyada variation par score barhta hai. Yeh parameters Android par locally run hote hain. Legacy evaluation pehle explore kiye hue, same-person data par hai; performance stored channel ke saath vary karti hai. Complete metrics Appendix A mein rakhne hain.

### Conceptual follow-up answers (not all in the main speech)

- P90 is the 90th percentile, not 90 degrees. It represents a high angle value with less dependence on one extreme sample than the maximum. P90 minus P10 measures the spread while reducing dependence on isolated extremes; it does not eliminate pose noise.
- Logistic regression learns a coefficient and intercept from labelled examples. The exported mean and scale standardize the input; the coefficient and intercept produce the error score. These are not hand-picked angle thresholds or calibrated confidence percentages.
- Two classifiers allow separate extension and movement assessments, including when both issues occur. Spoken correction additionally requires the runtime's biomechanical agreement and quality checks; the model alone does not decide every cue.
- Keeping sessions separate reduces same-recording overlap, but previously explored recordings from one person do not establish generalization to new people. The complete channel-specific metrics remain available in the planned appendix.

### Timing and status

Target approximately 60–70 seconds for the conceptual English version; rehearse the Roman Urdu version to the same budget. No performance percentage is singled out on the main slide. Original quantitative evidence is preserved. A single-slide editable review PPTX and preview have been delivered; source presentations remain unchanged. Owner confirmed the slide and corresponding speaking lines. Appendix A is planned and is not yet included in the single-slide review PPTX.

## Appendix A — Complete Legacy Model Evaluation (backup proposal)

Model-only diagnostic agreement with intended labels; not independent live-app accuracy. Previously explored same-person evaluation sessions. Stored left/right are paired channels of the same reps with uncertain physical working-arm identity. Each head/channel panel evaluates 64 reps; 96 original evaluation reps overall across both heads.

| Classifier / stored channel | Accuracy | Error precision | Error recall | Error F1 |
|---|---:|---:|---:|---:|
| Extension / left | 95.31% | 96.77% | 93.75% | 95.24% |
| Extension / right | 96.88% | 100.00% | 93.75% | 96.77% |
| Movement / left | 71.88% | 88.89% | 50.00% | 64.00% |
| Movement / right | 93.75% | 88.89% | 100.00% | 94.12% |

Use all rows with equal, readable type; do not highlight only the best values or make the weakest row unreadable. Full four-panel plot: `outputs/REP-AI-Iteration-3-Metrics/confusion-matrices.png`. If the figure and table do not fit at readable size, use Appendix A1 (matrices) and A2 (metrics/scope). Keep available on the same laptop for questions. Sources and denominators: `outputs/REP-AI-Iteration-3-Metrics/Evaluation-Report.md` and `verified-metrics.json`.

If asked about 64% F1: stored-left movement predictions miss 16 of 32 error labels, giving 50% recall. The cause is unresolved; do not assume it was the hidden arm. Runtime agreement/quality gates do not prove the model weakness is fixed or justify a higher independent accuracy claim.


## Latest checkpoint: Gremio faculty-feedback slide 5 delivered

Owner requested the previously approved feedback slide in the same template. Delivered editable five-slide deck `outputs/REP-AI-Gremio-Feedback/REP-AI-Slides-1-5.pptx` (1,826,143 bytes; SHA-256 `e69c58bb09dd7df4718ad64a8c0931401ac9cf5e063a48ebefdf30177840a6b9`). Slides 1–4 preserve the prior opening deck's content/geometry and render byte-identically, including original FAST logo. Slide 5 title: Faculty Feedback and Our Response. Native two-column table maps all three approved faculty comments to implemented integration/set summaries, live counting/model–rule spoken feedback, and focused working-arm/results workflow. Baseline states previous exercise selection and JSON feature collection. Does not claim complete redesign or overlay. Approved English and Roman Urdu explanations included in speaker notes. Gremio cyan/navy fonts and banded table style retained.

Supplied direct package/layout validators: zero findings and warnings. Exported five-slide deck reimported and rendered; slide 5 visually inspected. Automatic finalizer rejected its output as outside its real task workspace, so direct validation and verified unchanged copy used. No native PowerPoint inspection claimed. Private records: `work/rep-ai/gremio-feedback-2026-10-09/`. Source/template presentations, app, models and APK unchanged.

Next bounded step: owner review of slide 5, then adapt the approved Iteration 2 data / trained-model evidence slide to Gremio as slide 6. Quantitative appendix remains planned. No further slide/frontend work started.



## Latest checkpoint: earlier approved training slide adapted as Gremio slide 6

Owner requested the earlier slide 4, with a student-made evidence-oriented appearance rather than decorative perfection. Added it after faculty feedback as slide 6, preserving opening slides 1–5. Delivered `outputs/REP-AI-Gremio-Training/REP-AI-Slides-1-6.pptx` (1,832,166 bytes; SHA-256 `951b8d7666d82e9f05d21e08d9f94886c02a27a4648e3dc776efa7625b1bbdef`). Gremio heading retained, flat training details on left, exact full-precision selected Android model fields on right in a plain editable dark source excerpt. No fabricated terminal/editor chrome or screenshot claim. Original model asset unchanged and all eight parameters verified. Includes partitions 50/400 and 12/96, weighted standardization, class-balanced logistic regression, return-phase elbow P90 and shoulder P90−P10, local-inference evidence and visible same-person/channel-dependent evaluation limitation. English and Roman Urdu notes preserve conceptual explanation and timing around 60–70 seconds. Complete Appendix A remains planned, not assembled.

Supplied direct integrity/layout validators show zero findings/warnings. Exported deck reimported, all six slides rendered, original five PNGs byte-identical to delivered source deck, final slide visually inspected without clipping. Reference fonts Montserrat / Source Sans Pro retained, Consolas only for source excerpt. Node finalizer cannot spawn Python (EPERM), direct checks and hash-verified copy used. No native PowerPoint inspection claimed. Private build: `work/rep-ai/gremio-training-2026-10-09/`. No app/model/APK or source PPTX changes.

Next: owner review of slide 6. Then draft the Android coaching/verification progress slide as slide 7, using genuine available phone screenshots and implementation evidence in the owner's simpler evidence-oriented style. No new app work or manual verification requested.



## Latest checkpoint: Android coaching and verification slide 7 delivered

Owner approved proposed slide 7 and supplied two genuine phone screenshots. Selected the second, as agreed, with eight counted reps, seven movement flags of seven assessed/one unassessed, one extension flag of four assessed/four unassessed. No physical ground truth or screenshot-specific version asserted. Original full screenshot bytes embedded unchanged, without cropping, decorative frame or reconstructed UI. Screenshot source: `C:/Users/abdul/AppData/Local/Temp/codex-clipboard-dce8d9bd-7eb9-403e-8403-574ffb396b69.png`; SHA-256 `a8e37bfb5daa08ce59b4d684bea1882f1f953fdda9fe6ab57fcf1f9e064744a7`. Private durable original copy in build folder.

Delivered `outputs/REP-AI-Gremio-Mobile/REP-AI-Slides-1-7.pptx` (1,948,626 bytes; SHA-256 `3b7662618322d9a373548d74aa34969841772ffb8b4a549d4e60020bd013bc94`). Slide 7 title Live Bicep-Curl Coaching on Android. Left: selected-arm live counting, two spoken form corrections, classifier/biomechanical agreement with quality checks, meaningful assessed/unassessed set results. Smaller implementation verification cites 136 unique automated Android JVM tests and development normal/error recordings reviewed on both arms. Does not assert every six-condition release test passed, independent accuracy, all directions or broad device/person validation. English/Roman Urdu speaker notes target 55–60 seconds, distinguish screenshot output from live/audio demonstration and unassessed from correct. Caption Actual Android set summary. Plain Gremio source-evidence style retained.

All prior six slides preserve content/geometry and render byte-identically. Supplied direct integrity/layout validators zero findings/warnings; all seven exported slides reopened/rendered; new slide visually inspected. Node finalizer cannot spawn Python (EPERM), direct checks and verified copy used. No native PowerPoint inspection claimed. Private files: `work/rep-ai/gremio-mobile-2026-10-09/`. No app/model/APK or source deck changes.

Next bounded task: propose remaining-work slide 8 for owner approval, preserving committee one-minute slot and committed Iteration 4 squat/shoulder-press training plus live mobile coaching. Full quantitative Appendix A remains planned and must be assembled before treating final presentation as complete. Opening slides 1–4 collectively one minute, feedback slide 5 one minute, progress slides 6–7 two minutes, remaining slide 8 one minute, then working live demo (no demo video).


## Latest checkpoint: slide 7 verification block removed on owner annotation

Owner annotation requested deletion of Implementation verification because description was not fully visible. Removed exactly the heading and its two-line description from slide 7. All other slide 7 objects, raw phone screenshot, notes and slides 1–6 unchanged. Revised current deck: `outputs/REP-AI-Gremio-Mobile/REP-AI-Slides-1-7-Revised.pptx` (1,948,388 bytes; SHA-256 `92486becc1345917f5a6c3de121ef7db6b6f81929d2739ce25b040a32e0432b3`). Private build `work/rep-ai/gremio-mobile-revision-2026-10-09/`; supplied validators zero findings/warnings, exported file reopened, original six rendered identically, new slide visually checked. Verification evidence remains available in project records/notes, but is no longer on this main slide. Prior original deck preserved. Next remains proposal for slide 8 remaining work; Appendix A still planned.


## Latest checkpoint: brief remaining-work slide 8 delivered

Owner approved remaining-work proposal and requested a very brief slide with little detail. Added four native editable bullets: train squat/shoulder-press models using Iteration 2 JSON; integrate live counting, spoken corrections and set feedback; refine UI and add validated posture highlighting; validate across users/devices/views using F1, coverage and latency. All are planned work. English/Roman Urdu explanatory notes included with live-demo transition. Delivered eight-main-slide deck `outputs/REP-AI-Gremio-Main-Deck/REP-AI-FYP2-Mid-Slides-1-8.pptx` (1,952,349 bytes; SHA-256 `6779c6266dedb063a8a7ab41d82bcc9c1cf422c3976ec20aaa2581d1eb2105da`). Source is revised seven-slide deck with verification block removed; all prior seven slides unchanged in content/geometry and render byte-identically. Original FAST logo and genuine phone screenshot preserved.

Direct supplied package/layout validators zero findings/warnings, eight exported slides reopened/rendered, slide 8 visually inspected. Node finalizer cannot spawn Python EPERM, direct checks and verified copy used. No native PowerPoint inspection claimed. Private build `work/rep-ai/gremio-remaining-2026-10-09/`. No app/model/APK changes.

The eight main slides now follow committee outline: slides 1–4 overview one minute, slide 5 feedback one minute, slides 6–7 progress two minutes, slide 8 remaining work one minute, followed by working live demo. Appendix A with full metrics/confusion matrices is still planned and is NOT in this eight-slide file. Next bounded step: owner review, then quantitative backup slides/timing rehearsal as directed. Do not silently add a demo-video slide or extra mandatory main slide.


## Latest checkpoint: two quantitative backup slides and original evidence delivered

Owner requested two backup slides with evidence and concise technical explanations. Delivered ten-slide deck `outputs/REP-AI-FYP2-Mid-With-Backup/REP-AI-FYP2-Mid-With-Backup.pptx` (1,963,288 bytes; SHA-256 `9d9e49515b6b31ea96f5da8b9c065e30b990df279cb2889dd230c98efd37e858`). Eight approved main slides preserved byte-identically in rendered output, including revised slide 7 without verification block. Slide 9 Appendix A1 contains all four complete accuracy/error-precision/error-recall/error-F1 rows and N=64, fitting/evaluation counts, exact selected verified-report fields and visible legacy/same-person/channel scope. Slide 10 Appendix A2 contains four native editable 3x3 labelled confusion tables, axis/positive-class definitions, unique denominator and source caption. No fabricated terminal or editor screenshots. All five added tables editable; figures sourced from original saved records. All 64% F1 and 50% recall results retained. English/Roman Urdu notes include definitions, a concrete matrix example and honest weakness response. Backup slides only for questions after live demo, outside mandatory five-minute main talk.

`Evaluation-Evidence.zip` contains unchanged verified-metrics.json, original report.json, model bundle, both fitted artifacts, both per-rep manifests, source index/hash records, explanation and full backup speaking notes. Evaluation-Report.md was NOT copied: its historical phone paragraph claims six v0.8 conditions despite checkpoint missing-record qualifications. Only independently verified model figures are used. No report or app changes made. Evidence originals verified against six stored source hashes. All four matrices and metric values independently recomputed from frozen model parameters and manifests; max saved-logit difference 0, counts 400 fit/96 eval and 50/12 session identities checked disjoint. No model fitting/tuning or new phone recordings.

Supplied direct integrity/layout validators zero findings and zero warnings after native table fit adjustment. Ten-slide exported file reimported/rendered; two backup slides visually inspected. Node finalizer cannot spawn Python EPERM, direct validators and hash-verified copy used. No native PowerPoint inspection claimed. Private build: `work/rep-ai/gremio-appendix-2026-10-09/`. Current deck includes previously planned Appendix A, so that assembly gap is closed.

Next bounded step: owner review/rehearsal and live-demo preparation as directed. Presentation notes are explanatory, never a guarantee of no professor questions. App/frontend scope remains paused, v0.9 app/model/APK unchanged; broader validation and UI refinements remain planned.


## Latest checkpoint: backup slide labels removed and code-demo locations verified

Owner requested removal of Appendix A1/A2 from both backup titles, explanations, and actual project location for VS Code. Current deck is `outputs/REP-AI-FYP2-Mid-With-Backup/REP-AI-FYP2-Mid-Revised.pptx`, superseding the earlier title-labelled version. Titles now LEGACY MODEL EVALUATION and CONFUSION MATRICES. Only these two title texts changed, all ten slide XMLs canonically compared; main eight render bytes identical. Both revised slides visually inspected, direct supplied validators zero findings/warnings. Evidence ZIP remains unchanged and valid. No app/model/APK changes. Private build `work/rep-ai/gremio-backup-titles-2026-10-09/`.

Actual project folder to open: `outputs/rep-ai-curl-coach`. Verified demo logic: `ml/tools/probe_issue_features.py` lines 49-58 training/session split/scaler/logistic regression; Android `armcheck/CurlLearnedMath.kt` feature summaries and logit; `armcheck/CurlCoachingPolicy.kt` line 25 combines rule/model agreement, quality and UNKNOWN states; `rep/CurlRepDetector.kt` line 57 processCurl; asset `android/app/src/main/assets/curl_issue_models_v1.json`. Learned score is not calibrated confidence, paired stored channels are not independent/verified working-arm examples, and legacy metrics are model-only same-person diagnostics. Training runs on laptop, frozen parameters execute locally on Android. These files were read, not modified.

Final deck SHA-256: `5c06149466612fa9a66f962adfc4dfc9922b246acc04ef7314be784a93dd1f12`; bytes: 1963281.

