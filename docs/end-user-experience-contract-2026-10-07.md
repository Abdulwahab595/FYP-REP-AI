# End-user experience direction — owner/panel steering, 7 October 2026

Latest status, after final screenshot/ZIP intake: v0.9's setup/live/results interface is sufficient for the near mock demonstration within its supported scope. Normal, incomplete and elbow result screenshots are readable; normal/range raw data reproduce their summaries. The new cumulative export recovers both previously missing v0.8 right-error records, closing the six-condition availability gap. Newest v0.9 elbow remains screenshot-only because its raw stream is truncated. Owner explicitly asks to defer extra manual checks unless a blocker appears. Do not request another exercise/reinstallation now or imply the deferred checks passed. Preserve current APK/core and move toward exact iteration-specific edits for the supplied previous slide deck, retaining its design and generating no new presentation. Details: `phone-v09-recovered-audit-2026-10-07.md` and `presentation-context-2026-10-07.md`. Earlier sequencing below is historical.

The owner explicitly adopts the panel's advice: properly integrate implemented modules in the mobile app; make generated JSON meaningful to the user; guide setup and exercise through an understandable interface, voice or posture marking; improve ease of use. This is a product requirement, not a request to change model thresholds or hide uncertain results.

## Bounded next implementation

Updated sequencing, 7 October: the owner is willing to move forward if recreating the missing tests is not essential now. The two unavailable v0.8 right-error records remain an open validation item; they do not block presentation-only work using the existing verified core. Do not describe all six conditions as passed. Implement the user-facing flow gradually:

1. **Set up:** choose working arm, show supported side view and stationary-phone instructions, verify visible required joints, offer voice on/off and a brief audible check, then countdown. State tracking readiness without claiming automatic side-view verification.
2. **Exercise:** large live count toward eight, selected arm, clear tracking guidance and one short current correction. Preserve quality gates and cue cooldown. Eight is a target announcement, not an automatic stop or a cap that hides real extra reps.
3. **Finish:** retain guidance to finish lowering and hold still; explain when the last return is ready. Avoid presenting unresolved movement as completed form assessment.
4. **Set result:** show repetitions counted, each supported error's flagged/assessed count, how many could not be checked, and one understandable next-set recommendation. A zero-flagged result with unknown reps must not become “perfect form” or a fabricated accuracy score. Let the user start the next set easily.
5. **Evidence:** keep recording export in More options as support/project evidence. The normal user sees their results rather than being asked to inspect JSON or attach a file to this conversation. Preserve detailed diagnostics for audit and explain export completion clearly.

Voice form corrections already use trained-model/rule agreement and fixed text-to-speech sentences. Target announcements come from the repetition counter. The interface must not claim the classifier generates natural-language coaching or judges unsupported errors.

Posture highlighting is optional and follows verified camera-preview coordinate mapping, selected-arm landmarks, and quality handling. Never show a confident red/green posture judgment on hidden or unreliable joints. First priority is a clear usable flow, not decorative work.

## Quality gates

Keep model weights, measurement/count logic and all safety/uncertainty gates frozen during the interface change. Recheck existing meaningful JVM regressions for affected presentation/speech/session behavior, build and inspect the Android screens, then one short phone rehearsal covering setup, cue, Finish and summary. Carry forward left/right and normal/error evidence; do not treat a rehearsed demo as population validation.

Current open inputs: complete new right-incomplete/right-elbow exports; one later mixed-form presentation rehearsal; broader people/devices/direction coverage remains outside established evidence. Truncated received ZIPs warrant export/transfer usability attention, but their root cause is not yet known.

First implementation checkpoint: a structured set-results dialog, based only on final saved assessments, with per-check coverage, one next-set tip and a return to setup. Setup/live-screen redesign and posture marking remain later steps. Android build/tests and explicit visual-verification status must accompany the checkpoint; no phone update is implied by a source change.

Second checkpoint, 7 October: v0.9 packages that results screen with setup checklist/voice toggle/Test voice and clearer live guidance. Signature/build/tests verified; actual phone layout and playback still pending. Initial phone check is setup/sample only, followed by a short end-to-end set. Posture overlay is not implemented; current guidance uses voice and text. Detailed status in `coach-ui-v09-checkpoint-2026-10-07.md`.
