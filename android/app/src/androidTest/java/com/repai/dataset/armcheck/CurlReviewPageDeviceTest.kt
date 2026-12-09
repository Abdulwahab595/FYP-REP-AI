package com.repai.dataset.armcheck

import android.view.View
import android.view.ViewGroup
import android.graphics.Bitmap
import android.graphics.Color
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.io.File
import com.google.gson.JsonParser

/** Verifies the real WebView entry page, bundled script and first rendered pose. */
@RunWith(AndroidJUnit4::class)
class CurlReviewPageDeviceTest {
    @Test fun localBlobVideoLoadsAndAdvancesInTheRealReviewWebView() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val directory = File(context.filesDir, "arm_checks").apply { mkdirs() }
        val id = "coach_webview_test_${System.nanoTime()}"
        val writer = CurlSetVideo(directory, id)
        var finalized = false
        var dialog: CurlMovementDialog? = null
        val disposed = AtomicBoolean(false)
        val played = CountDownLatch(1)
        val lastState = AtomicReference("not loaded")
        try {
            repeat(12) { frame ->
                val bitmap = Bitmap.createBitmap(160, 240, Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(if (frame < 6) Color.RED else Color.BLUE)
                    writer.append(bitmap, 1000L + frame * 200)
                } finally { bitmap.recycle() }
            }
            val video = checkNotNull(writer.finish()) { writer.issue ?: "Video was not saved" }
            finalized = true
            val points = listOf(0, 8, 11, 12, 14, 16, 23, 24).mapIndexed { i, joint ->
                CurlReplayPoint(joint, 0.4 + i % 2 * 0.04, 0.12 + i * 0.08, 0.99)
            }
            val clip = CurlReplayClip(160, 240, 2200, (0..11).map {
                CurlReplayFrame(it * 200L, points)
            }, 0L)
            val review = CurlMovementReview("right", 1, 1, listOf(CurlReplayRep(
                1, CurlIssueState.UNKNOWN, CurlIssueState.UNKNOWN, null, clip)), video.fileName)
            ActivityScenario.launch(ArmCheckActivity::class.java).use { scenario ->
                try {
                    scenario.onActivity { activity ->
                        val window = CurlMovementDialog(activity, review)
                        dialog = window
                        window.show()
                        fun find(view: View): WebView? {
                            if (view is WebView) return view
                            if (view is ViewGroup) for (i in 0 until view.childCount) {
                                find(view.getChildAt(i))?.let { return it }
                            }
                            return null
                        }
                        val webView = checkNotNull(find(checkNotNull(window.window).decorView))
                        fun checkPlaying() {
                            if (disposed.get()) return
                            webView.evaluateJavascript("""(() => {
                                const v = document.getElementById('user-video');
                                const p = document.getElementById('play');
                                if (!v || !p) return 'page not ready';
                                if (v.readyState >= 2 && !p.disabled && !window.__testPlayRequested) {
                                    window.__testPlayRequested = true; p.click();
                                }
                                return JSON.stringify({ready: v.readyState, time: v.currentTime,
                                    width: v.videoWidth, error: v.error?.message,
                                    passed: v.currentSrc.startsWith('blob:') && v.videoWidth === 160 &&
                                        v.videoHeight === 240 && v.currentTime > 0.15 &&
                                        !!document.querySelector('#user-skeleton line')});
                            })()""") { value ->
                                if (disposed.get()) return@evaluateJavascript
                                lastState.set(value)
                                val state = runCatching {
                                    JsonParser.parseString(JsonParser.parseString(value).asString).asJsonObject
                                }.getOrNull()
                                if (state?.get("passed")?.asBoolean == true) played.countDown()
                                else webView.postDelayed({ checkPlaying() }, 100)
                            }
                        }
                        checkPlaying()
                    }
                    val passed = played.await(20, TimeUnit.SECONDS)
                    assertTrue("Local video did not play: ${lastState.get()}", passed)
                } finally {
                    disposed.set(true)
                    instrumentation.runOnMainSync { dialog?.dismiss() }
                }
            }
        } finally {
            if (!finalized) writer.finish()
            File(directory, "$id.mp4").delete()
            File(directory, "$id.video.pending").delete()
        }
    }

    @Test fun savedSetReviewLoadsItsLocalPageAndPlaybackControls() {
        val loaded = CountDownLatch(1)
        val disposed = AtomicBoolean(false)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        var dialog: CurlMovementDialog? = null
        ActivityScenario.launch(ArmCheckActivity::class.java).use { scenario ->
            try {
                scenario.onActivity { activity ->
                    val points = listOf(0, 8, 11, 12, 14, 16, 23, 24).mapIndexed { i, joint ->
                        CurlReplayPoint(joint, 0.4 + i % 2 * 0.04, 0.12 + i * 0.08, 0.99)
                    }
                    val pose = CurlReplayClip(360, 640, 1000, listOf(
                        CurlReplayFrame(0, points), CurlReplayFrame(1000, points)))
                    val review = CurlMovementReview("right", 1, 1, listOf(CurlReplayRep(
                        1, CurlIssueState.UNKNOWN, CurlIssueState.UNKNOWN, null, pose)))
                    val window = CurlMovementDialog(activity, review)
                    dialog = window
                    window.show()
                    fun findWebView(view: View): WebView? {
                        if (view is WebView) return view
                        if (view is ViewGroup) for (i in 0 until view.childCount) {
                            findWebView(view.getChildAt(i))?.let { return it }
                        }
                        return null
                    }
                    val webView = checkNotNull(findWebView(checkNotNull(window.window).decorView))
                    fun checkLoaded() {
                        if (disposed.get()) return
                        webView.evaluateJavascript(
                            """Boolean(document.getElementById('rep')?.options.length === 1 &&
                                document.querySelector('#guide polygon') &&
                                document.querySelector('#user-skeleton line') &&
                                document.getElementById('play')?.textContent === 'Play')"""
                        ) { value ->
                            if (disposed.get()) return@evaluateJavascript
                            if (value == "true") {
                                assertEquals("https://repai.local/review.html", webView.url)
                                loaded.countDown()
                            } else webView.postDelayed({ checkLoaded() }, 100)
                        }
                    }
                    checkLoaded()
                }
                assertTrue("Saved-set page failed to render its controls and recorded pose",
                    loaded.await(15, TimeUnit.SECONDS))
            } finally {
                disposed.set(true)
                instrumentation.runOnMainSync { dialog?.dismiss() }
            }
        }
    }
}
