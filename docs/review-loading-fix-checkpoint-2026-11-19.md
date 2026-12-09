# Review-page loading fix

Latest phone feedback: the owner now sees the review page and animated pose beside the reference. The screenshot's left title Your movement and status Recorded pose indicate fallback instead of actual video. Inspect the existing set's ZIP, especially video/video_issue and matching MP4, before changing the encoder or player. Page opening is now demonstrated on the phone. Actual-person playback remains unresolved.

The owner installed v0.11 and supplied a screenshot of the review dialog showing a failed data:text/html load with ERR_HTTP_RESPONSE_CODE_FAILURE. The local request interceptor only served the MP4 and returned 404 for other requests. Its rejection of the embedded entry-page request caused the displayed failure.

## v0.12 change

CurlMovementDialog now uses loadUrl with the explicit local page address https://repai.local/review.html. The WebViewClient serves the fully assembled HTML for that main-frame GET before routing media requests to CurlVideoResource. Navigation accepts that same entry address. The compiled dialog bytecode was checked for WebView.loadUrl with the correct address. Existing video/pose playback assets are byte-identical to v0.11.

The real WebView regression test CurlReviewPageDeviceTest opens the production dialog and checks that the rep picker, playback button, authored guide and recorded-pose lines render. It compiled successfully but has not run because no Android device is connected. Earlier DOM tests did not exercise Android entry-page loading.

## Verified software build

APK is C:/Users/abdul/Documents/Codex/2026-09-29/d/outputs/REP-AI-Curl-Coach-v0.12-Review-Loading-Fix.apk, 62,711,766 bytes. SHA-256 is 2d4b192ef5192066825c6e9d2e08ae8247678d45b5eb9679537b637ab0797aae. Version code 12 and signing certificate match the existing app for an update.

App build, 140 JVM tests, Android-test compilation and lint succeeded. Lint reports 87 warnings and zero errors. The bundled playback script checks also passed again for both arms. Pose and learned classifier assets match v0.11.

Build evidence is work/curl-review-loading-fix-build-2026-11-19.log. The receipt is work/rep-ai/review-page-fix-2026-11-19/verification-receipt.json. Device checks for page rendering, video capture, alignment and live counting performance remain pending.

## Next user step

Install v0.12 as an update. Record a short two-rep side-view set with form coaching enabled and open Finish → Review movement. Confirm that the review page opens and displays the person with pose overlay beside the guide. Export the sets-and-videos ZIP for independent video/timestamp inspection. Existing saved recordings survive a normal signed update, but the current UI requires a newly completed set to populate the in-memory Last set summary.
