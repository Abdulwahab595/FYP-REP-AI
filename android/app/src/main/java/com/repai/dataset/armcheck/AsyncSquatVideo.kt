package com.repai.dataset.armcheck

import android.graphics.Bitmap
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal data class SquatVideoResult(val info: CurlVideoInfo?, val issue: String?,
    val failure: CurlVideoFailure?, val dropped: Int)

/** One copied frame at a time. Encoding cannot stall the pose-analysis executor.
 * MPImage.close recycles its input, so this worker owns a distinct bitmap copy.
 */
internal class AsyncSquatVideo(directory: File, sessionId: String) {
    private val worker = Executors.newSingleThreadExecutor()
    private val writer = CurlSetVideo(directory, sessionId)
    private val occupied = AtomicBoolean(false)
    private var lastAcceptedMs = -1L
    private var dropped = 0
    private var finished: SquatVideoResult? = null
    @Volatile private var copyIssue: String? = null

    fun offer(bitmap: Bitmap, modelTimeMs: Long) {
        if (finished != null || (lastAcceptedMs >= 0 && modelTimeMs-lastAcceptedMs < 250)) return
        if (!occupied.compareAndSet(false, true)) { dropped++; return }
        var copy: Bitmap? = null
        try {
            copy = checkNotNull(bitmap.copy(Bitmap.Config.ARGB_8888, false))
            val owned = copy
            worker.execute {
                try { writer.append(owned, modelTimeMs) }
                finally { owned.recycle(); occupied.set(false) }
            }
            lastAcceptedMs = modelTimeMs
        } catch (error: Exception) {
            copy?.takeIf { !it.isRecycled }?.recycle()
            occupied.set(false)
            copyIssue = "video_frame_copy_or_queue_failed: ${error.javaClass.simpleName}"
        }
    }

    fun finish(): SquatVideoResult {
        finished?.let { return it }
        val result = try {
            val info = worker.submit<CurlVideoInfo?> { writer.finish() }.get(15, TimeUnit.SECONDS)
            SquatVideoResult(info, writer.issue ?: copyIssue, writer.failure, dropped)
        } catch (error: Exception) {
            SquatVideoResult(null, "video_finish_failed: ${error.javaClass.simpleName}", null, dropped)
        } finally { worker.shutdown() }
        finished = result
        return result
    }
}
