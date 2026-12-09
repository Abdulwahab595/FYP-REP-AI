package com.repai.dataset.armcheck

import android.graphics.Bitmap
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.SystemClock
import android.util.Log
import java.io.File

/** Encodes the actual analyzed frames on the capture worker, using their model times. */
internal class CurlSetVideo(private val directory: File, sessionId: String) {
    private val destination = File(directory, "$sessionId.mp4")
    private val temporary = File(directory, "$sessionId.video.pending")
    private var codec: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var track = -1
    private var width = 0
    private var height = 0
    private var sourceWidth = 0
    private var sourceHeight = 0
    private var origin = -1L
    private var last = -1L
    private var frameCount = 0
    private var writtenFrames = 0
    private val submittedTimes = mutableListOf<Long>()
    private var pixels = IntArray(0)
    private val outputInfo = MediaCodec.BufferInfo()
    private var stage = "not_started"
    private var encoderName: String? = null
    private var inputPlanes = emptyList<Map<String, Int>>()
    var issue: String? = null
        private set
    var failure: CurlVideoFailure? = null
        private set

    private fun initialize(bitmap: Bitmap) {
        stage = "create_folder"
        check(directory.isDirectory || directory.mkdirs())
        sourceWidth = bitmap.width
        sourceHeight = bitmap.height
        val scale = minOf(1.0, 640.0 / maxOf(sourceWidth, sourceHeight))
        width = (sourceWidth * scale).toInt() / 2 * 2
        height = (sourceHeight * scale).toInt() / 2 * 2
        require(width >= 2 && height >= 2)
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            setInteger(MediaFormat.KEY_BIT_RATE, 1_200_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, 12)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT601_NTSC)
            setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
            setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            if (Build.VERSION.SDK_INT >= 29) setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        }
        stage = "select_encoder"
        val name = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(format)
            ?: error("AVC frame encoder unavailable")
        encoderName = name
        stage = "create_muxer"
        muxer = MediaMuxer(temporary.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        stage = "create_encoder"
        codec = MediaCodec.createByCodecName(name)
        stage = "configure_encoder"
        checkNotNull(codec).configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        stage = "start_encoder"
        checkNotNull(codec).start()
        pixels = IntArray(width * height)
    }

    fun append(bitmap: Bitmap, modelTimestampMs: Long) {
        if (issue != null) return
        try {
            stage = "source_bitmap"
            check(!bitmap.isRecycled) { "Source bitmap was released before video encoding." }
            if (codec == null) initialize(bitmap)
            check(bitmap.width == sourceWidth && bitmap.height == sourceHeight)
            check(modelTimestampMs > last)
            drain(false)
            val encoder = checkNotNull(codec)
            stage = "dequeue_input"
            val inputIndex = encoder.dequeueInputBuffer(20_000)
            check(inputIndex >= 0) { "Encoder input stalled" }
            stage = "get_input_image"
            val image = checkNotNull(encoder.getInputImage(inputIndex)) { "YUV input unavailable" }
            if (inputPlanes.isEmpty()) inputPlanes = image.planes.map { plane ->
                mapOf("row_stride" to plane.rowStride, "pixel_stride" to plane.pixelStride,
                    "capacity" to plane.buffer.capacity(), "limit" to plane.buffer.limit(),
                    "position" to plane.buffer.position(), "read_only" to if (plane.buffer.isReadOnly) 1 else 0)
            }
            stage = "scale_bitmap"
            val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
            try {
                stage = "read_bitmap_pixels"
                scaled.getPixels(pixels, 0, width, 0, 0, width, height)
                stage = "fill_yuv_planes"
                fillImage(image)
            } finally {
                if (scaled !== bitmap) scaled.recycle()
            }
            if (origin < 0) origin = modelTimestampMs
            val pts = (modelTimestampMs - origin) * 1000
            stage = "queue_input"
            encoder.queueInputBuffer(inputIndex, 0, width * height * 3 / 2, pts, 0)
            submittedTimes += pts
            last = modelTimestampMs
            frameCount++
            drain(false)
        } catch (error: Exception) {
            Log.w("CurlSetVideo", "Set video capture failed", error)
            saveFailure(error)
            release()
            temporary.delete()
        }
    }

    private fun fillImage(image: Image) {
        check(image.planes.size == 3 && image.width >= width && image.height >= height)
        val y = image.planes[0]
        val u = image.planes[1]
        val v = image.planes[2]
        val yOffset = y.buffer.position()
        val uOffset = u.buffer.position()
        val vOffset = v.buffer.position()
        val yBuffer = y.buffer
        val uBuffer = u.buffer
        val vBuffer = v.buffer
        for (row in 0 until height) {
            for (column in 0 until width) {
                val pixel = pixels[row * width + column]
                val red = (pixel shr 16) and 255
                val green = (pixel shr 8) and 255
                val blue = pixel and 255
                yBuffer.put(yOffset + row * y.rowStride + column * y.pixelStride, CurlVideoPixels.y(red, green, blue))
                if (row % 2 == 0 && column % 2 == 0) {
                    // Average the 2x2 chroma block to reduce colour aliasing.
                    val p2 = pixels[row * width + column + 1]
                    val p3 = pixels[(row + 1) * width + column]
                    val p4 = pixels[(row + 1) * width + column + 1]
                    val r = (red + ((p2 shr 16) and 255) + ((p3 shr 16) and 255) + ((p4 shr 16) and 255)) / 4
                    val g = (green + ((p2 shr 8) and 255) + ((p3 shr 8) and 255) + ((p4 shr 8) and 255)) / 4
                    val b = (blue + (p2 and 255) + (p3 and 255) + (p4 and 255)) / 4
                    uBuffer.put(uOffset + row / 2 * u.rowStride + column / 2 * u.pixelStride, CurlVideoPixels.u(r, g, b))
                    vBuffer.put(vOffset + row / 2 * v.rowStride + column / 2 * v.pixelStride, CurlVideoPixels.v(r, g, b))
                }
            }
        }
    }

    /** Returns true only when the encoder has emitted its end-of-stream buffer. */
    private fun drain(wait: Boolean): Boolean {
        val encoder = checkNotNull(codec)
        while (true) {
            stage = "dequeue_output"
            val index = encoder.dequeueOutputBuffer(outputInfo, if (wait) 10_000 else 0)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                stage = "start_muxer"
                check(track == -1)
                track = checkNotNull(muxer).addTrack(encoder.outputFormat)
                checkNotNull(muxer).start()
            } else if (index >= 0) {
                try {
                    if (outputInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && outputInfo.size > 0) {
                        stage = "validate_output_timestamp"
                        check(track >= 0)
                        check(writtenFrames < submittedTimes.size &&
                            outputInfo.presentationTimeUs == submittedTimes[writtenFrames]) {
                            "Expected output " + submittedTimes.getOrNull(writtenFrames) +
                                " us, received " + outputInfo.presentationTimeUs + " us"
                        }
                        val data = checkNotNull(encoder.getOutputBuffer(index))
                        data.position(outputInfo.offset)
                        data.limit(outputInfo.offset + outputInfo.size)
                        stage = "write_video_sample"
                        checkNotNull(muxer).writeSampleData(track, data, outputInfo)
                        writtenFrames++
                    }
                    if (outputInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                } finally {
                    encoder.releaseOutputBuffer(index, false)
                }
            } else if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                return false
            }
        }
    }

    fun finish(): CurlVideoInfo? {
        try {
            if (issue != null) return null
            stage = "finish_frame_count"
            check(frameCount >= 2)
            val encoder = checkNotNull(codec)
            val deadline = SystemClock.elapsedRealtime() + 3000
            var input = -1
            while (input < 0 && SystemClock.elapsedRealtime() < deadline) {
                drain(false)
                input = encoder.dequeueInputBuffer(10_000)
            }
            check(input >= 0)
            stage = "queue_end_of_stream"
            encoder.queueInputBuffer(input, 0, 0, (last - origin) * 1000 + 83_333,
                MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            var ended = false
            while (!ended && SystemClock.elapsedRealtime() < deadline) ended = drain(true)
            stage = "validate_finished_video"
            check(ended && track >= 0 && writtenFrames == frameCount)
            stage = "stop_muxer"
            checkNotNull(muxer).stop()
            checkNotNull(muxer).release()
            muxer = null
            stage = "commit_video_file"
            check(temporary.length() > 0 && temporary.renameTo(destination))
            return CurlVideoInfo(destination.name, origin, last, width, height, frameCount)
        } catch (error: Exception) {
            Log.w("CurlSetVideo", "Set video finalization failed", error)
            saveFailure(error)
            return null
        } finally {
            release()
            temporary.delete()
        }
    }

    private fun saveFailure(error: Exception) {
        issue = "video_recording_failed_pose_data_saved"
        failure = CurlVideoFailure(stage, encoderName, width, height, frameCount, writtenFrames,
            error.javaClass.name, error.message?.take(800),
            (error as? MediaCodec.CodecException)?.diagnosticInfo,
            error.stackTrace.take(10).map { it.toString() }, inputPlanes)
    }

    private fun release() {
        try { codec?.stop() } catch (_: Exception) { }
        try { codec?.release() } catch (_: Exception) { }
        try { muxer?.release() } catch (_: Exception) { }
        codec = null
        muxer = null
    }
}
