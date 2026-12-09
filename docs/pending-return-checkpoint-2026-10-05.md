# Pending return logic — completed 5 October 2026

Implemented `CurlPendingReturn.kt`, a pure Kotlin component around the existing cycle observer. Counting observations and final return measurements are separate. A stable pause creates a pending measurement; continued lowering updates it. A sustained next flexion resolves the preceding return. No elapsed pause alone releases a form assessment.

The last return can resolve only when the caller declares an explicit set end and supplies fresh, stable observations in the same monotonic timebase. Automatic target/time stops, interruptions, stale frames, unresolved lowering and caller-reported tracking/view failures yield UNKNOWN. Stop does not create a new completed cycle. Duplicate/backward timestamps do not advance evidence; outputs are immutable and emitted once. Memory retains one pending cycle and a bounded recent-angle window.

The observer gained only a read-only getter for its accepted smoothed angle, avoiding a second smoothing pass. Existing detector/counting logic is unchanged. Caller-provided view failures are handled, but this component does not itself detect an invalid camera view.

## Validation

**63 JVM tests passed, zero failures:** the previous 53 plus 10 pending-return tests. Coverage includes:

- All 1,292 saved development-video observations, with eight observer cycles retained in each clip and no duplicated/lost assessment IDs.
- The real incomplete-extension cycle 4: its provisional endpoint is at 21.899 s and below 120 degrees; the resolved return uses later evidence at or after 22.999 s and exceeds 130 degrees.
- A synthetic pause followed by full extension: no early output, then a resolved return above 165 degrees when the next curl starts.
- Explicit stable last return, automatic/interrupted stops, stale evidence, Stop during the first unfinished movement, and Stop while still lowering.
- Tracking loss, invalid-view input, invalid angles, frame gaps, duplicate/backward timestamps, and continuous curls.
- The previous exact four-phone-session counter replay remains passing.

Report: `curl-pending-return-test-report.json`. Run manifest and source hashes are referenced inside it. Reproduce with `android/tools/run_kotlin_checks.ps1 -SkipReplay`; use `-ReportPath` to preserve historical reports. The compact video regression fixture is `android/app/src/test/resources/curl_development_return_replay.json`, derived from existing hashed replay files without repeating pose inference.

## Integration contract and limits

Supply each raw selected-arm pixel-scaled angle and tracking/view issue to `advance`. Consume `observedCycle` for separate movement tracking and `finalized` for return measurements. RESOLVED means a return measurement is available, not that exercise form is correct. Preserve `cycleId` to avoid duplicate messages. Use `returnTimestampMs` when delimiting later full-cycle measurements; the original observed endpoint may precede continued lowering.

Do not wire the current eight-count auto-stop directly to a positive last-rep verdict. `AUTOMATIC_STOP` deliberately leaves pending assessment unknown; the app's final-rep experience requires a separate integration decision. No numerical form thresholds, classifier, feedback UI, APK build or physical-phone validation are included here.

## Exact next small task

Implement a separate, configurable assessment component for the two supported target errors: incomplete extension and upper-arm/elbow movement. Use finalized return evidence, confidence/view validity, and cycle measurements; keep uncertain observations unknown and avoid any overall perfect-form verdict. Add focused tests and development replay checks before Android UI integration. Do not repeat video extraction or this completed pending-return implementation.
