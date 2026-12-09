# Experimental agreement coaching — contract fixed before implementation replay

The next Android candidate (v0.8) uses the already frozen Iteration 2 issue models
as necessary participants in form feedback. No training, parameter search, angle
threshold change, opposite-arm synthesis or new video extraction is included.
This is a limited prototype promotion, not population validation. Model artifact
bytes retain their original research/export metadata. Runtime records separately
identify the agreement-coaching policy and whether models participate in speech.

For each issue independently: PRESENT + POSITIVE becomes PRESENT; NOT_OBSERVED +
NEGATIVE becomes NOT_OBSERVED; either unknown/unassessed or a disagreement becomes
UNKNOWN. Only PRESENT can create a correction. Preserve both original outputs and
the final decision/reason. Require confirmed setup, resolved return, correct
session/arm/cycle/model identity, finite model input/score and passing model quality.
Do not use a forced diagnostic score as an eligible prediction. Counts remain
independent. No forced correction on uncertain frames and no generic form score.

If models cannot load, form coaching is unavailable: retain counting, say so in
the UI/summary and record UNKNOWN decisions. Do not silently fall back to spoken
rule-only feedback in agreement mode. Count-only remains available explicitly.
Legacy logging mode stays available to regression tools, but production capture
explicitly requests the new policy. `assessment` in a v2 record is the final
coaching decision; `rule_assessment` preserves raw rule results and `learned`
preserves the model outcome, features and uncertainty.

Use that same final assessment for live text, correction requests and summaries.
Keep established timing: at most one correction per newly finalized rep, six-second
freshness, eight seconds before repeating the same words, target announcement once
at eight with priority, no correction after the eight-rep target or during lost
tracking. An explicit Finish can affect the summary but does not speak a new form
correction. Count/Finish behavior and all quality gates remain unchanged.

Extract timing into a pure tested policy. Save speech dispatch attempts (including
muted/unavailable/rejected), with rep/session identity and time; these are not
playback confirmations. Reject attempts from another session or whose form text
does not match its finalized final assessment. Do not add asynchronous audio
callbacks to this checkpoint.

Validate all nine rule/model combinations, independent per-issue failures, missing
models, setup/return/identity exclusions, actual model vetoes, serialization,
speech timing and summary consistency. Replay the ten saved v0.6 sessions against
the Finish-v2 baseline, and the six earlier development fixtures. Preserve raw
counts/returns/measurements/rules/model features and scores, while reporting how
agreement changes final feedback coverage. These are development/regression data;
the mixed-set presentation sequence and new live voice path require a phone test.
