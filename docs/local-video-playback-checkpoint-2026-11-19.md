# Local video playback checkpoint — 19 November 2026

## Owner follow-up after delivery

Owner reports the updated review “now looks correct.” Treat this as user-reported phone success, with independent visual/alignment/performance verification still limited to the evidence below. They asked about the right reference: it is an authored illustrative animation of the expected movement, not a trained-classifier output or an independently validated technique demonstration. The current implemented review can be shown at the supervisor meeting; reference technique review and broader validation remain outstanding. No additional app modification is required merely to present this milestone.

## Verified phone evidence

Owner supplied `C:/Users/abdul/Downloads/rep33.zip`, 14,660,156 bytes, 11 entries: ten coaching JSON records and one MP4. No built-in video diagnostic report is included. Latest session is `coach_right_1795041454928_498b92a1-94d8-41fa-bfea-5400ba0aba15`, captured using v0.13 on Samsung SM-A065F / Android SDK 35.

The latest set has eight counted right-arm reps and 195 saved pose/video frames. Its 480×640 MP4 is 9,094,516 bytes, covering 50.792 seconds. All 195 frames decoded successfully with OpenCV. Every decoded MP4 timestamp matches the corresponding saved model timestamp minus the video origin (maximum floating-point delta about 7.3e-12 ms). A decoded frame was visually inspected: it contains the actual person. Thus the v0.13 bitmap-lifetime correction worked on this phone. `video_issue` and `video_failure` are null.

This is not evidence of eight correct reps. All eight straightening decisions are UNKNOWN (`rule_uncertain:tracking_quality_low`). All eight upper-arm decisions are NOT_OBSERVED (`rule_and_model_agree_no_issue`). Wrist confidence is below 0.8 in 104 of the 195 set frames. Median frame interval is 241 ms; maximum is 963 ms. No thresholds or form decisions were changed during the playback fix.

The previous screenshot recognized the local MP4 but showed a native play poster and a clock stuck at zero. Recording validity is now established. The exact reason for WebView's intercepted-URL playback failure is still unproven.

## v0.14 changes

- `CurlVideoData.kt` exposes only the already-validated selected private video to bundled JS as bounded 192 KiB base64 chunks. The page reconstructs an MP4 Blob and uses an object URL, avoiding an HTTP media request. No Internet permission, external service or new library was added.
- `CurlMovementDialog.kt` attaches the read-only video bridge, installs WebChromeClient, permits scripted muted media playback and removes the bridge on destruction. Existing navigation and file-access restrictions remain.
- `curl_review/index.html` permits Blob media in its CSP. `review.js` handles loading/read failures, enables Play once metadata is available, preloads local media, and shows Starting until the play promise resolves. Rep selection/pause invalidate a pending start. Video/frame timestamps continue to control the overlay.
- Player load, metadata, readiness, media errors, seeking and first-presented-frame events are saved in `filesDir/REP_AI_video_playback.json`, with app/device/browser details. Export includes this report and the existing capture diagnostic if present.
- `CurlSavedSets.latest` reopens the newest readable finalized private coaching record, validates its identity/schema and review consumers, and skips broken files. Activity restoration cannot replace a newly started/saved session. The user can use More options → Last set summary after updating without another exercise set. This is latest-set restoration, not a full history screen.
- Version code 14; name `0.14-curl-local-video-playback`. Capture records use the same version string. Counting, training, quality gates and model assets are unchanged.

## Verification completed

- Build `:app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:lintDebug` succeeded offline using the existing signing key.
- All **143 JVM tests** passed, including saved-record round trip preserving final decisions/video offsets and latest-set lookup skipping corrupt/mismatched/incomplete files.
- Actual production JS passed pose replay and video-clock/overlay/seek/stale-frame/fallback checks for both arms. The actual 9,094,516-byte Samsung MP4 was reassembled byte-for-byte identically through 47 bridge-shaped chunks. Loading-state, start-promise cancellation and read-failure recovery checks passed.
- Compiled app code decoded the owner's actual JSON and restored it through `CurlSavedSets.latest`, preserving eight reps, 195 frames and first-rep video offset 12,578 ms.
- Lint: zero errors, 93 warnings. Android test APK compiled, including a real-WebView Blob playback/clock/overlay test. **Device tests were not executed; no phone is connected and the owner has no USB cable.** Do not equate JS mocks or desktop video decoding with verified Samsung WebView playback.
- Packaged review assets exactly match final source. Packaged form model and pose model exactly match v0.13. Package/version verified, APK signature matches v0.13.

## Delivery and next microstep

APK: `C:/Users/abdul/Documents/Codex/2026-09-29/d/outputs/REP-AI-Curl-Coach-v0.14-Local-Video-Playback.apk`

62,729,322 bytes; SHA-256 `3cef14e5c6c9827a82b137c14c6d838eaf90ee7e2dbfb7742fdc68a08d7c412f`.

Install as an **update**, preserving the current installation and saved files. Open More options → Last set summary → Review movement → Play. Reuse the existing saved set; no new physical curls are needed. Ask whether the actual person is visible and the video/clock move. If playback fails, use Back to set → Close → More options → Export sets and videos ZIP and inspect `REP_AI_video_playback.json` before another speculative change.

Do not claim phone playback is fixed until that evidence arrives. Follow-up performance/coverage improvements are separate from this bounded playback task. Authored reference technique review, squat/shoulder-press collection and training, full history and broader final-evaluation validation remain outstanding.

Evidence and verification scripts: `work/rep-ai/video-playback-2026-11-19/` (`export-analysis.json`, `mp4-decode-analysis.json`, `verify-local-video.cjs`, `VerifySavedSet.java`, decoded frames, actual JSON/MP4, `final-receipt.json`). Build log: `work/curl-local-video-build-2026-11-19.log`.
