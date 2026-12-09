# Video image lifetime fix and built-in phone check

Latest feedback: owner sees Your recording and a native video placeholder, with playback stuck at 0.0 / 5.1 seconds. This indicates the local file is recognized but playback is unresolved. A fresh v0.13 ZIP containing the actual MP4 and built-in video-check report is pending. The locally available ZIP remains the older v0.12 export. Phone video playback is still unverified.

Owner has no USB cable. The existing ZIP proves video capture failed before a completed MP4 was saved on Samsung SM-A065F. The uploaded records include only the general failure code.

## Source-level defect found

Inspecting the exact bundled MediaPipe 0.10.14 classes established that MPImage.close calls its BitmapImageContainer.close, which calls Bitmap.recycle. ArmCheckCapture previously closed MPImage immediately after pose inference, then attempted video encoding from the recycled bitmap.

The corrected order is pose inference, video encoding from the upright bitmap, then MPImage.close in finally. Compiled ArmCheckCapture bytecode confirms this order. Evidence is work/rep-ai/video-failure-2026-11-19/mediapipe-image-ownership.txt and capture-fixed-bytecode.txt. A source-bitmap guard also gives an explicit error if this lifetime contract is violated again.

This is a definite code defect. The phone result after its correction still needs verification, including any additional encoder or playback issue.

## v0.13 phone check

The More options menu now includes **Check video capture**. It encodes six generated red/blue frames at 480x640 with the production recorder and MediaPipe bitmap ownership, checks the MP4 sample timestamps, then decodes frames and checks dimensions and colours. The temporary test-pattern MP4 is cleaned up.

The report is saved as REP_AI_video_check.json and included by **Export sets and videos ZIP**, even when there are no exercise sets. The report uses schema video-check-v1 and test_pattern_only=true. Treat it as a diagnostic report when inspecting a returned ZIP. Existing coach_*.json files remain exercise set records.

Video failures now retain stage, encoder, frame counts, image plane layout, exception type/message, codec diagnostic and stack. Those details are saved both in the test report and in a newly captured set's video_failure field. Busy-state controls keep the check separate from an active set.

## Verification

The first v0.13 app build, 141 JVM tests, Android-test compilation and lint completed successfully. The regression test checks that detailed failure fields survive JSON export. The built-in check still needs execution on the Samsung phone.

The final build including the source-bitmap guard completed successfully. All 141 JVM tests passed, the Android tests compiled, and lint completed with 92 warnings and zero errors. Evidence is work/curl-video-diagnostic-final-build-2026-11-19.log.

Delivery is C:/Users/abdul/Documents/Codex/2026-09-29/d/outputs/REP-AI-Curl-Coach-v0.13-Video-Fix-and-Check.apk, 62,899,855 bytes. SHA-256 is 2fd9614f9a1c91398192a81534e632ddcfad04a186bfe0797af08b8cb009afb0. The update signature matches v0.12. The packaged review assets match their source and both model assets match v0.12. The APK contains the diagnostic menu, report filename, failure model and source-bitmap guard. Receipt is work/rep-ai/video-failure-2026-11-19/v13-verification-receipt.json.

## Next user step

Install v0.13 as an update, tap More options → Check video capture, wait for the result, then export and share the ZIP. This provides hardware evidence without another exercise recording. After the report passes review, confirm the actual camera-to-video overlay with a short new set.
