package com.repai.dataset.armcheck

import android.content.Context
import android.os.Build
import android.util.Base64
import android.webkit.JavascriptInterface
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.io.RandomAccessFile

/** Supplies only the selected video to the bundled page, without an HTTP media request. */
class CurlVideoData(private val context: Context, private val file: File?) {
    private val events = ArrayDeque<JsonObject>()

    @JavascriptInterface
    fun size(): Long = file?.length() ?: 0

    @JavascriptInterface
    fun readChunk(offset: Long): String {
        val source = file ?: return ""
        if (offset < 0 || offset >= source.length()) return ""
        return try {
            RandomAccessFile(source, "r").use { input ->
                input.seek(offset)
                val bytes = ByteArray(minOf(192 * 1024L, input.length() - offset).toInt())
                input.readFully(bytes)
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
        } catch (error: Exception) {
            android.util.Log.w("CurlVideoData", "Could not read selected video", error)
            ""
        }
    }

    @JavascriptInterface
    @Synchronized
    fun report(json: String) {
        if (json.length > 4096) return
        try {
            val event = JsonParser.parseString(json).asJsonObject
            event.addProperty("received_at_epoch_ms", System.currentTimeMillis())
            events.addLast(event)
            if (events.size > 80) events.removeFirst()
            val report = JsonObject().apply {
                addProperty("schema_version", "video-playback-v1")
                addProperty("device_model", Build.MODEL)
                addProperty("android_sdk", Build.VERSION.SDK_INT)
                addProperty("app_version", context.packageManager.getPackageInfo(context.packageName, 0).versionName)
                addProperty("video_file", file?.name)
                addProperty("video_bytes", file?.length())
                add("events", Gson().toJsonTree(events.toList()))
            }
            val destination = reportFile(context)
            val temporary = File(context.filesDir, "REP_AI_video_playback.pending")
            temporary.writeText(report.toString(), Charsets.UTF_8)
            check(temporary.renameTo(destination))
        } catch (error: Exception) {
            android.util.Log.w("CurlVideoData", "Could not save playback diagnostic", error)
        }
    }

    companion object {
        fun reportFile(context: Context) = File(context.filesDir, "REP_AI_video_playback.json")
    }
}
