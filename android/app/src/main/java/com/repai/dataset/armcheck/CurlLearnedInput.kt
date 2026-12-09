package com.repai.dataset.armcheck

data class CurlLearnedInput(
    val cycleId: Int, val issue: CurlLearnedIssue, val activeArm: String,
    val feature: Double?, val qualityScreenPasses: Boolean, val reasons: List<String>,
    val samples: Int? = null, val maximumGapMs: Long? = null,
    val featureVersion: String = "normalized-fiveframe-time32-issue-summary-v1"
)

/** Exact research preprocessing; eligibility is separate from forced numeric output. */
object CurlLearnedInputAdapter {
    fun extract(
        observations: List<ArmObservation>, side: ActiveArm, issue: CurlLearnedIssue,
        cycleId: Int, startMs: Long, endMs: Long?, resolved: Boolean, viewCaution: Boolean = false
    ): CurlLearnedInput {
        fun unknown(reason: String) = CurlLearnedInput(cycleId, issue, side.wireName, null, false, listOf(reason))
        if (!resolved) return unknown("unresolved_return")
        if (observations.size < 2 || observations.zipWithNext().any { (a,b) -> b.timestampMs <= a.timestampMs })
            return unknown("invalid_timestamps")
        if (endMs == null || endMs <= startMs) return unknown("invalid_resolved_bounds")
        val first = observations.indexOfFirst { it.timestampMs == startMs }
        val last = observations.indexOfFirst { it.timestampMs == endMs }
        if (first < 0 || last <= first) return unknown("missing_boundary_observation")
        val historyStart = (first - 4).coerceAtLeast(0)
        fun angle(o: ArmObservation): Double? = when (issue) {
            CurlLearnedIssue.INCOMPLETE_EXTENSION -> side.elbow(o.normalizedAngles)
            CurlLearnedIssue.UPPER_ARM_MOVEMENT -> if (side == ActiveArm.LEFT)
                o.normalizedAngles.leftShoulder else o.normalizedAngles.rightShoulder
        }
        val history = observations.subList(historyStart, last + 1)
        if (history.any { angle(it)?.let { v -> !v.isFinite() || v !in 0.0..180.0 } != false })
            return unknown("invalid_required_angle_including_history")
        val smoothed = (first..last).map { i ->
            (maxOf(historyStart, i - 4)..i).map { angle(observations[it])!! }.average()
        }
        // Match NumPy linspace/interp and the explicit float32 tensor conversion.
        val duration = (endMs - startMs).toDouble()
        val step = duration / 31.0
        var low = 0
        val sequence = DoubleArray(32) { position ->
            val query = if (position == 31) duration else position * step
            while (low < smoothed.lastIndex - 1 &&
                (observations[first + low + 1].timestampMs - startMs).toDouble() < query) low++
            val high = (low + 1).coerceAtMost(smoothed.lastIndex)
            val from = (observations[first + low].timestampMs - startMs).toDouble()
            val to = (observations[first + high].timestampMs - startMs).toDouble()
            val value = if (position == 31) smoothed.last() else
                smoothed[low] + (smoothed[high] - smoothed[low]) / (to - from) * (query - from)
            value.toFloat().toDouble()
        }
        val feature = CurlLearnedMath.feature(sequence, issue)
        val joints = if (issue == CurlLearnedIssue.INCOMPLETE_EXTENSION) side.joints.take(3)
            else listOf(side.joints[0],side.joints[1],side.joints[3])
        var confidence = true; var geometry = true
        for (o in history) {
            val points = o.landmarks.associateBy { it.index }
            for (id in joints) {
                val point = points[id]
                confidence = confidence && point != null && listOf(point.visibility, point.presence).all {
                    it != null && it.isFinite() && it in .8..1.0
                }
                geometry = geometry && point != null && listOf(point.x,point.y).all {
                    it != null && it.isFinite() && it in 0.0..1.0
                }
            }
        }
        val maximumGap = history.zipWithNext().maxOf { (a,b) -> b.timestampMs - a.timestampMs }
        val reasons = mutableListOf<String>()
        if (feature == null) reasons += "too_few_return_positions"
        if (!confidence) reasons += "required_joint_confidence"
        if (!geometry) reasons += "required_joint_out_of_frame_or_missing"
        if (maximumGap > 500) reasons += "observation_gap"
        if (viewCaution) reasons += "recorded_view_caution"
        return CurlLearnedInput(cycleId, issue, side.wireName, feature, reasons.isEmpty(), reasons,
            last - first + 1, maximumGap)
    }
}
