package com.repai.dataset.armcheck

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.SystemClock
import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.google.mediapipe.framework.image.BitmapImageBuilder
import java.io.File

internal data class CurlVideoCheckReport(
    val schemaVersion: String = "video-check-v1",
    val startedAtEpochMs: Long,
    val device: Map<String, String>,
    val testPatternOnly: Boolean = true,
    val passed: Boolean,
    val stage: String,
    val recording: CurlVideoInfo?,
    val captureFailure: CurlVideoFailure?,
    val exceptionType: String?,
    val message: String?,
    val sampleTimesUs: List<Long>,
    val decodedColors: Map<String, Int>,
    val encoders: List<Map<String, String>>
)

/** Uses the production writer with a synthetic pattern matching the phone's 480x640 frames. */
internal object CurlVideoCheck {
    fun reportFile(context: Context) = File(context.filesDir, "REP_AI_video_check.json")

    fun run(context: Context): CurlVideoCheckReport {
        val started = System.currentTimeMillis()
        val directory = File(context.cacheDir, "video-check")
        val session = "video_check_" + started
        val writer = CurlSetVideo(directory, session)
        var recording: CurlVideoInfo? = null
        var stage = "record_test_pattern"
        var passed = false
        var errorType: String? = null
        var message: String? = null
        val sampleTimes = mutableListOf<Long>()
        val decodedColors = mutableMapOf<String, Int>()
        try {
            for (frame in 0..5) {
                val bitmap = Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(if (frame < 3) Color.RED else Color.BLUE)
                val input = BitmapImageBuilder(bitmap).build()
                try {
                    writer.append(bitmap, 1000L + frame * 180)
                } finally {
                    input.close()
                }
                if (writer.issue != null) break
                SystemClock.sleep(180)
            }
            recording = writer.finish()
            check(recording != null) { "Video capture failed. Detailed encoder error is saved in this report." }
            stage = "read_mp4_timestamps"
            val file = File(directory, recording.fileName)
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(file.absolutePath)
                check(extractor.trackCount == 1)
                extractor.selectTrack(0)
                while (extractor.sampleTime >= 0) {
                    sampleTimes += extractor.sampleTime
                    if (!extractor.advance()) break
                }
                check(sampleTimes == (0..5).map { it * 180_000L }) { "Encoded sample times differ from the input." }
            } finally {
                extractor.release()
            }
            stage = "decode_test_pattern"
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                for ((name, time) in listOf("red" to 180_000L, "blue" to 720_000L)) {
                    val frame = checkNotNull(retriever.getFrameAtTime(time, MediaMetadataRetriever.OPTION_CLOSEST))
                    try {
                        check(frame.width == 480 && frame.height == 640) { "Decoded dimensions changed." }
                        decodedColors[name] = frame.getPixel(frame.width / 2, frame.height / 2)
                    } finally {
                        frame.recycle()
                    }
                }
                check(Color.red(checkNotNull(decodedColors["red"])) > 200 &&
                    Color.blue(checkNotNull(decodedColors["blue"])) > 200) { "Decoded colour test failed." }
            } finally {
                retriever.release()
            }
            passed = true
            stage = "complete"
        } catch (error: Exception) {
            errorType = error.javaClass.name
            message = error.message?.take(800)
        } finally {
            File(directory, "$session.mp4").delete()
            File(directory, "$session.video.pending").delete()
        }
        val encoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter {
            it.isEncoder && it.supportedTypes.any { type -> type.equals("video/avc", true) }
        }.map { codec ->
            try {
                val caps = codec.getCapabilitiesForType("video/avc")
                mapOf("name" to codec.name, "color_formats" to caps.colorFormats.joinToString(),
                    "supports_480x640" to caps.videoCapabilities.isSizeSupported(480, 640).toString())
            } catch (error: Exception) {
                mapOf("name" to codec.name, "capabilities_error" to error.toString())
            }
        }
        val report = CurlVideoCheckReport(startedAtEpochMs = started,
            device = mapOf("model" to Build.MODEL, "manufacturer" to Build.MANUFACTURER,
                "android_sdk" to Build.VERSION.SDK_INT.toString(),
                "app_version" to context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()),
            passed = passed, stage = stage, recording = recording, captureFailure = writer.failure,
            exceptionType = errorType, message = message, sampleTimesUs = sampleTimes,
            decodedColors = decodedColors, encoders = encoders)
        val gson = GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
            .serializeNulls().create()
        val file = reportFile(context)
        val temporary = File(file.parentFile, "REP_AI_video_check.pending")
        temporary.writeText(gson.toJson(report), Charsets.UTF_8)
        check(temporary.renameTo(file)) { "Could not save the video diagnostic report." }
        return report
    }
}
