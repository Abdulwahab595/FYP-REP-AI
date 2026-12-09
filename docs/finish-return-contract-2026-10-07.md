# Explicit Finish contract — 7 October 2026

This bounded change repairs the final-return decision and exposes the same decision
to the live screen. It does not train models, change counting, enable learned speech,
or implement the presentation mockup. The original v0.6 APK and phone evidence remain
frozen. The ten saved v0.6 sessions are regression/development evidence, not a fresh
accuracy test; three earlier left-range attempts have unconfirmed physical counts.

## Contract fixed before replaying the changed implementation

An explicit Finish may resolve an already counted pending return when accepted
frames are fresh, the existing 400 ms / at least three samples / 3-degree recent
stability condition holds, and no new flexion is active or awaiting its existing
150 ms direction confirmation. Use the observer's existing 6-degree motion
hysteresis to distinguish a possible new bend from small settled variation. Do
not independently require the final sample to remain within 3 degrees of an old
maximum: that compares different times and confuses local stability with peak
retention. No numeric configuration or form/model threshold changes.

Retain the measured maximum and its timestamp as the return endpoint, as before.
Readiness is only a read-only indication of whether an explicit stop could settle
the pending return; it never publishes an assessment, freezes its endpoint, creates
a rep, or changes recording state. Continued lowering can still extend the endpoint.
Calculate frame freshness from the current elapsed clock, including inference delay.
Finish rechecks readiness using its actual press-processing time; an earlier ready
indication cannot authorize stale evidence.

Unstable lowering, insufficient recent evidence, stale/invalid tracking, pending
reversal, an active unfinished curl, and automatic/interrupted stop retain their
conservative treatment. Readiness does not certify correct form or a correct view.
The user can still end a set when unready; the count is saved, with unsupported
assessment left unknown. No extra motion or automatic eighth-rep stop is required.

## Acceptance checks

- Synthetic settled small drift, pending reversal, continued lowering, first
  incomplete curl, stale frames, gaps, repeat Finish, and read-only readiness.
- Exact original ten-session count/event replay; compare every previously resolved
  rule/model result and both runs with/without model logging.
- The stable left-elbow ending is expected to resolve. The unstable right-normal
  ending must remain unknown with the original frames; no future frames invented.
- Recompute the newly available fifth-rep model result from original observations
  independently; do not assume it detects movement in another direction.
- Compile, JVM tests, Android build/lint, preserve evidence and the unchanged frozen
  model/data/APK hashes. A built UI still needs physical-phone validation.

## Following checkpoint

Specify and test conservative per-issue rule/model agreement for spoken feedback,
keeping quality gates and disagreements unassessed. Do not promote a learned
positive solely to eliminate this record's unknown outcome. Direction coverage and
same-owner/single-device limitations remain open. Ship the combined candidate for
a small phone rehearsal after that work, avoiding an unnecessary install here.
