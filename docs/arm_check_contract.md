# Arm-check capture contract (checkpoint 2)

This Android checkpoint checks explicit physical-arm selection before model training resumes. Package `com.repai.dataset.armcheck`, app version `0.2-arm-check`, minimum SDK 24. Original collector package was `com.repai.dataset`; it can remain installed separately.

**Meeting presentation update, 1 October:** v0.3 (`0.3-curl-demo`) is named REP-AI Curl and retains this package, capture schema, pose pipeline, angle definitions and counter behaviour. It exposes live progress, a per-rep tone, selected-arm angle and elapsed time, initial-position and wrong-selection guidance, and a recorded-set summary. The new summary contains count, time and tracking observations, with no inferred form verdict. Export moved to the More options menu. Readiness is a read-only view of the detector's existing initial-down state; it does not change detection. All 1,356 original phone frames replay with identical counter states. `docs/curl_meeting_demo_validation.json` records validation and the outstanding physical UI rehearsal.

## Capture and counting

- Explicit physical left/right selection; no automatic side inference and no mirrored or fabricated opposite-arm channels.
- CameraX rear camera in portrait, RGBA frames, latest-frame backpressure; source rotation applied to an upright bitmap before pose estimation.
- MediaPipe Pose Landmarker Lite 0.10.14 in VIDEO mode, synchronously on a single background camera executor. Preview is live; synchronous pose results cannot leak across session boundaries through delayed result callbacks.
- Target 83 ms between accepted frames; achieved rate depends on device speed. Raw camera nanoseconds, monotonic model milliseconds and receipt elapsed time are retained for measurement.
- Per-frame landmark index, normalized x/y/z, visibility and presence retained. If no pose exists, an empty landmark list and null angles are retained, without interpolation.
- Save both normalized-coordinate and aspect-corrected pixel-coordinate 2D angles. Selected elbow counting uses the latter. The `feature_version` explicitly distinguishes these from legacy features.
- Selected shoulder, elbow, wrist and hip must be in frame and have visibility >= 0.5; presence >= 0.5 when provided. These are provisional diagnostic gates, not validated form confidence.
- Five-sample trailing smoothing and selected-arm movement/phase feed the existing `CurlRepDetector`. The adapter routes the selected elbow to the detector's sole motion input without changing physical left/right stored observations. The old detector and collector source files remain unchanged.
- Missing/unreliable selected-arm observations or gaps > 500 ms discard an unfinished cycle. Completed total is retained. Repeated/backward timestamps do not advance detector state.
- Finish never invokes the old detector's partial-rep finalization. Automatic stop after 8 detected reps, 180 seconds or 2,200 saved frames; manual finish and backgrounding preserve shorter diagnostics. These counter boundaries are not verified ground-truth rep annotations.

## Saved data and export

`arm-check-v1` is continuous diagnostic data, not the legacy eight-rep training schema. Each JSON records session ID, provisional participant_001, selected arm, unverified intended label, start time, device details, feature/model versions, stop reason, detected count, incomplete-cycle flag and frames. Gson produces locale-independent JSON; missing values are null. Camera code converts nonfinite landmark values to null.

Each frame includes observation and counter state. The observations contain all supplied landmarks and both angle sets; no raw image or audio is saved. App-private `arm_checks/` stores JSON via a temporary file and rename. Save errors retain the in-memory record for retry; pending unsaved data is not guaranteed to survive process termination. UI only reports success after the write/rename succeeds.

System document picker exports completed JSON files as one ZIP to the user's chosen destination. App does not automatically upload recordings. Export errors remain visible and can be retried. Do not place this ZIP or its contents into `ml/data/raw`: that loader expects the legacy schema.

## Validation boundary

JVM tests exercise geometry, real detector state, side routing, tracking gaps, partial stops, bounded sessions and JSON. Android compilation/lint and APK signature/package checks complement these tests. They do not exercise a physical camera, verify Android UI interactions, measure device latency, or establish model accuracy. The first phone check is still required.

The owner's left-only and right-only checks with the other arm still are evidence about the current camera pipeline. They cannot by themselves recover unknown active-arm labels or participant diversity in the old dataset. No form model is trained or enabled in this APK.
