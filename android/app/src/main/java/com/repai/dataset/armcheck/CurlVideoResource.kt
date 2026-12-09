package com.repai.dataset.armcheck

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream

/** Serves only this dialog's MP4, including byte ranges requested by the player. */
internal class CurlVideoResource(directory: File, fileName: String?) {
    val file: File? = fileName?.takeIf { it.endsWith(".mp4") && File(it).name == it }
        ?.let { File(directory, it).canonicalFile }
        ?.takeIf { it.parentFile == directory.canonicalFile && it.isFile && it.length() > 0 }

    fun respond(request: WebResourceRequest): WebResourceResponse {
        val video = file
        val uri = request.url
        if (video == null || uri.scheme != "https" || uri.host != "repai.local" ||
            uri.path != "/set-video.mp4" || request.method !in setOf("GET", "HEAD")) {
            return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found",
                emptyMap(), ByteArrayInputStream(ByteArray(0)))
        }
        val header = request.requestHeaders.entries.firstOrNull { it.key.equals("Range", true) }?.value
        val range = CurlVideoRange.parse(header, video.length())
        if (range == null) {
            return WebResourceResponse("video/mp4", null, 416, "Range Not Satisfiable",
                mapOf("Content-Range" to "bytes */" + video.length()), ByteArrayInputStream(ByteArray(0)))
        }
        val headers = mutableMapOf("Accept-Ranges" to "bytes", "Content-Length" to range.length.toString(),
            "Cache-Control" to "no-store")
        if (header != null) headers["Content-Range"] = "bytes " + range.start + "-" + range.end + "/" + video.length()
        if (request.method == "HEAD") return WebResourceResponse("video/mp4", null,
            if (header == null) 200 else 206, if (header == null) "OK" else "Partial Content",
            headers, ByteArrayInputStream(ByteArray(0)))
        val input = video.inputStream()
        input.channel.position(range.start)
        return WebResourceResponse("video/mp4", null, if (header == null) 200 else 206,
            if (header == null) "OK" else "Partial Content", headers, LimitedStream(input, range.length))
    }

    private class LimitedStream(input: InputStream, private var remaining: Long) : FilterInputStream(input) {
        override fun read(): Int {
            if (remaining == 0L) return -1
            val result = `in`.read()
            if (result >= 0) remaining--
            return result
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (remaining == 0L) return -1
            val result = `in`.read(buffer, offset, minOf(length.toLong(), remaining).toInt())
            if (result > 0) remaining -= result
            return result
        }

        override fun skip(count: Long): Long {
            val skipped = `in`.skip(count.coerceAtLeast(0).coerceAtMost(remaining))
            remaining -= skipped
            return skipped
        }

        override fun available(): Int = minOf(`in`.available().toLong(), remaining).toInt()
    }
}
