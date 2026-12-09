package com.repai.dataset.armcheck

import com.google.gson.Gson

internal data class CurlReplayPoint(
    val index: Int,
    val x: Double,
    val y: Double,
    val confidence: Double
)

internal data class CurlReplayFrame(val timeMs: Long, val points: List<CurlReplayPoint>)
internal data class CurlReplayClip(
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val frames: List<CurlReplayFrame>,
    val videoStartMs: Long? = null,
    val phasePeakMs: Long? = null
)

internal data class CurlReplayRep(
    val number: Int,
    val straightening: CurlIssueState,
    val upperArm: CurlIssueState,
    val correction: String?,
    val clip: CurlReplayClip?,
    val unevenPress: CurlIssueState? = null
) {
    val flagged: Boolean get() = straightening == CurlIssueState.PRESENT || upperArm == CurlIssueState.PRESENT || unevenPress == CurlIssueState.PRESENT
}

/** Adapts finalized set data for playback without repeating the form checks. */
internal data class CurlMovementReview(
    val arm: String,
    val count: Int,
    val initialRep: Int,
    val reps: List<CurlReplayRep>,
    val videoFileName: String? = null,
    val exercise: String = "bicep_curl"
) {
    fun toJson(): String = Gson().toJson(this)

    companion object {
        private val replayJoints = setOf(0, 7, 8, 11, 12, 13, 14, 15, 16, 23, 24)

        fun from(record: CurlCoachRecord): CurlMovementReview? {
            val arm = ActiveArm.entries.firstOrNull { it.wireName == record.activeArm } ?: return null
            val reps = record.reps.map { rep ->
                val returned = rep.returned
                val cycle = returned.observedCycle
                val end = maxOf(cycle.endMs, returned.returnTimestampMs ?: cycle.endMs)
                CurlReplayRep(
                    returned.cycleId, rep.assessment.incompleteExtension.state,
                    rep.assessment.elbowMovement.state, rep.assessment.correction,
                    clip(record.frames, cycle.startMs, end, arm, record.video)
                )
            }
            val initial = reps.firstOrNull { it.flagged && it.clip != null }
                ?: reps.firstOrNull { it.clip != null } ?: return null
            return CurlMovementReview(arm.wireName, record.detectedReps, initial.number, reps, record.video?.fileName)
        }

        private fun clip(frames: List<CurlCoachFrame>, start: Long, end: Long,
                         arm: ActiveArm, video: CurlVideoInfo?): CurlReplayClip? {
            if (start < 0 || end <= start) return null
            val window = frames.asSequence().map { it.observation }.filter { it.timestampMs in start..end }
                .distinctBy { it.timestampMs }.sortedBy { it.timestampMs }.toList()
            val geometry = window.firstOrNull {
                it.geometry.processedWidth > 0 && it.geometry.processedHeight > 0
            }?.geometry ?: return null
            val samples = window.map { observation ->
                val points = if (observation.geometry != geometry) emptyList()
                else observation.landmarks.mapNotNull { point ->
                    val x = point.x ?: return@mapNotNull null
                    val y = point.y ?: return@mapNotNull null
                    if (point.index !in replayJoints || x !in 0.0..1.0 || y !in 0.0..1.0) return@mapNotNull null
                    val visibility = point.visibility?.takeIf { it in 0.0..1.0 } ?: 0.0
                    val presence = point.presence?.takeIf { it in 0.0..1.0 } ?: 0.0
                    CurlReplayPoint(point.index, x, y, minOf(visibility, presence))
                }
                CurlReplayFrame(observation.timestampMs - start, points)
            }
            val movingArm = arm.joints.take(3)
            if (samples.count { sample -> movingArm.all { joint ->
                    sample.points.any { it.index == joint && it.confidence >= 0.5 }
                } } < 2) return null
            val videoStart = video?.positionMs(start)?.takeIf { video.positionMs(end) != null }
            return CurlReplayClip(
                if (videoStart != null) checkNotNull(video).width else geometry.processedWidth,
                if (videoStart != null) checkNotNull(video).height else geometry.processedHeight,
                end - start, samples, videoStart)
        }
    }
}
