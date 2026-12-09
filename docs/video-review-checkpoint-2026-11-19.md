# Recorded-person review on Android

## Authorized task

The supervisor asked for the actual person with a pose overlay on the left of the comparison, alongside the existing reference. The owner approved implementation with verification between steps. The first device-verification APK is now built and software checks are complete.

## Implementation

- `CurlSetVideo.kt` encodes the upright camera bitmaps used for pose analysis as silent AVC MP4, up to 640 pixels on the long side and approximately the tracking stream's 12 frames per second. Each submitted presentation time is the observation's model timestamp minus the first encoded timestamp. Encoded sample times and frame counts must match the submitted sequence before saving is accepted.
- `CurlVideoTiming.kt` defines the MP4 metadata and RGB-to-YUV conversion. The camera analysis stream, frame dimensions and rotation remain the source of both the real-person video and pose. A separate camera recording clock is unnecessary with this approach.
- Capture saves the MP4 and optional video metadata alongside the JSON. The JSON includes a video failure status when encoding fails and preserves counting/assessment data. Failed temporary video files are removed. JSON-save retry retains the finalized video reference.
- The review payload includes per-rep offsets into the set video. `CurlVideoResource.kt` exposes only that selected file to the embedded page through a private intercepted URL, including byte ranges for seeking. A missing/failed video falls back to the pose replay.
- The left review panel uses a video element with the saved skeleton overlaid. Native decoded-frame presentation times drive the overlay where the WebView supports them. Rep changes reject callbacks outside the selected rep window. Scrubbing, half speed, restart and skeleton visibility are retained. The guide keeps its own timing.
- Setup states that set video is saved on the phone. The export menu explicitly includes videos, and ZIP export contains JSON plus completed matching MP4 files.
- Version code is 11, version name `0.11-curl-video-review`. No new dependency or paid API.

## Software verification completed

The actual review JavaScript passed DOM-harness checks with saved eight-rep left- and right-arm data, for both legacy pose replay and simulated video playback. Checks include exact joint projection, seeking, half speed, stale callbacks from the previous rep and video-error fallback. These tests found and fixed a loading-state exception before delivery. These are logic tests, not actual media decoding or Android visual tests.

All 140 JVM tests passed with no failures, errors or skips. They cover video time origin, invalid/out-of-bounds byte ranges, colour conversion and resolved return-window linkage. The Android-test APK also compiled. Its instrumented `CurlSetVideoDeviceTest` encodes red/blue bitmaps on the phone, checks all MP4 sample timestamps and decodes frames to check dimensions and colours. This test has not run because ADB reported no attached device.

The complete final build, tests, Android-test compilation and lint succeeded. Lint reports 87 warnings and zero errors. Review of the affected media classes found the known bundled-JavaScript and English-text warnings. Restricted builds previously failed to write signing/report files. A normal-access build resolved this without changing the signing configuration or existing key. Final evidence is in `work/curl-video-review-final-build-2026-11-19.log`.

APK delivery is `C:/Users/abdul/Documents/Codex/2026-09-29/d/outputs/REP-AI-Curl-Coach-v0.11-Person-Video-Review.apk`, 62,711,762 bytes. SHA-256 is `c628280eeacf543f8c51f317d59027854efd36be4ba7bd443d602c46bbcfd553`. The signature is valid and matches v0.10. All bundled review assets match the final source. The pose and learned model assets match v0.10 byte for byte. The APK contains the new video encoder, metadata and local video-serving code. Machine receipt is `work/rep-ai/android-video-review-2026-11-18/verification-receipt.json`, with JS verification in the same directory.

## Next verification boundary

Install v0.11 as an update. Record two normal curls in a fixed side view with coaching enabled, finish lowering and hold, then Finish. Open Review movement, play at 0.5x, select each rep and toggle the skeleton. Confirm that actual video appears and the overlay follows the arm. Export the sets-and-videos ZIP for inspection of MP4 timestamps, geometry and live counting behaviour. Older JSON-only recordings retain pose replay. Physical encoder support, live performance and Android WebView rendering remain unverified until this check. Keep the reference guide's technique review pending.
