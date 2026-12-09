# Exercise-specific correction wording

## v0.24 shoulder checks

The separate uneven-press assessment adds “Press both arms upward together, keeping your hands level.” When the same saved rep has both incomplete extension and uneven press, its cue is “Straighten both arms further and press them upward together.” The target announcement uses the corresponding next-set tip. These cues use final independent findings; an unknown check does not trigger its correction. The existing two-second freshness window, six-second shared cooldown and per-rep consumption are preserved.

## v0.23 wording stage

v0.23 describes the movement to change in each supported check. Shared text in `CoachCorrectionText.kt` keeps spoken corrections and saved guidance consistent. This step changes wording; it does not introduce a new assessment.

| Supported finding | Correction |
| --- | --- |
| Curl incomplete extension | Lower with control and let your arm straighten further. |
| Curl upper-arm movement | Keep your upper arm steady by your side. |
| Shoulder-press incomplete upward extension | Press upward with control and straighten your arms further. |
| Direct squat insufficient depth | Squat lower with control, aiming for thighs parallel to the floor. |

The upper-arm cue stays direction-neutral because the check does not reliably identify a specific direction of drift. The extension-only shoulder cue describes arm extension; the new uneven check has its own cue above. The squat cue reflects the direct flow's existing depth target. The saved next-set tip retains the comfortable-range qualification.

Earlier saved squat modes retain wording appropriate to their assessment: the personal-reference mode says to lower toward its saved depth target; the earlier preview uses a general depth cue. Reopening an older result does not change its saved class, measurements, count or recorded speech attempts. The displayed corrective guidance uses the updated wording.

## Preserved behavior

- Curl speech consumes the final assessment, preserving model/rule agreement and per-issue unknown results. Its same-correction cooldown remains eight seconds and its final-assessment freshness window remains six seconds.
- Shoulder speech retains its two-second freshness window and six-second correction cooldown.
- Squat working-rep speech retains its two-second freshness window and eight-second correction cooldown.
- Repeated events, bad tracking and uncertain results retain their existing handling. Each set keeps its existing target-announcement priority, including next-set corrections where already supported.
- Recording, speech logging, voice controls, TTS dispatch, model parameters, quality checks, counting and review playback remain unchanged.

The wording-edit manifest records every intended substitution. Verification reconstructs each changed input from the v0.22 commit and compares it with the build source. Saved native summary/review payloads are compared with v0.22 while allowing only the tip/correction strings to change.

## Phone check

Install the update over the existing app. Existing saved sets can be used to inspect the revised guidance and the summary/review flow. The new phrases can be heard during the next live set when their matching findings occur. A TTS queue record alone does not prove that a phrase was audible. The v0.22 native summary/navigation check remains pending until the user confirms it.
