package com.repai.dataset.armcheck

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.widget.LinearLayout
import android.widget.TextView
import java.io.ByteArrayInputStream
import java.io.File

/** Displays only bundled rendering code and the selected set's pose data. */
internal class CurlMovementDialog(
    context: Context,
    review: CurlMovementReview,
    recordingDirectory: String = "arm_checks"
) : Dialog(context, android.R.style.Theme_Material_NoActionBar) {
    private val video = CurlVideoResource(File(context.filesDir, recordingDirectory.also {
        require(it in setOf("arm_checks", "shoulder_checks", "squat_checks"))
    }), review.videoFileName)
    private val document = run {
        fun asset(name: String) = context.assets.open("curl_review/$name").bufferedReader().use { it.readText() }
        asset("index.html")
            .replace("/* GUIDE_RENDERER */", asset("guide-renderer.js"))
            .replace("/* BODY_RENDERER */", asset("recorded-body-renderer.js"))
            .replace("/* PLAYBACK_SCRIPT */", asset("review.js"))
            .replace("<!-- SET_PAYLOAD -->",
                review.copy(videoFileName = video.file?.name).toJson())
    }
    private val webView = WebView(context)

    init {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(20, 24, 30))
            addView(LinearLayout(context).apply {
                orientation=LinearLayout.HORIZONTAL
                gravity=Gravity.CENTER_VERTICAL
                val pad=CoachUi.dp(context,12)
                setPadding(pad,CoachUi.dp(context,8),pad,CoachUi.dp(context,8))
                addView(CoachUi.actionButton(context,"‹ Summary",false).apply {
                    textSize=14f
                    contentDescription="Return to set summary"
                    setOnClickListener { dismiss() }
                },LinearLayout.LayoutParams(CoachUi.dp(context,112),-2))
                addView(TextView(context).apply {
                    text="Movement review";textSize=16f;setTextColor(Color.WHITE)
                    typeface=Typeface.DEFAULT_BOLD;setPadding(pad,0,0,0)
                },LinearLayout.LayoutParams(0,-2,1f))
            },LinearLayout.LayoutParams(-1,-2))
            addView(webView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        setContentView(root)
        webView.setBackgroundColor(Color.rgb(20, 24, 30))
        webView.settings.apply {
            javaScriptEnabled = true // Required by the bundled animation and playback controls.
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
            mediaPlaybackRequiresUserGesture = false
        }
        webView.webChromeClient = WebChromeClient()
        webView.addJavascriptInterface(CurlVideoData(context.applicationContext, video.file), "repAIVideo")
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.url.toString() != PAGE_URL
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                if (request.isForMainFrame && request.method == "GET" &&
                    request.url.toString() == PAGE_URL) {
                    return WebResourceResponse("text/html", "UTF-8", 200, "OK",
                        mapOf("Cache-Control" to "no-store"),
                        ByteArrayInputStream(document.toByteArray(Charsets.UTF_8)))
                }
                return video.respond(request)
            }
        }
        webView.loadUrl(PAGE_URL)
    }

    override fun onStop() {
        webView.removeJavascriptInterface("repAIVideo")
        webView.stopLoading()
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
        super.onStop()
    }

    companion object {
        private const val PAGE_URL = "https://repai.local/review.html"
    }
}
