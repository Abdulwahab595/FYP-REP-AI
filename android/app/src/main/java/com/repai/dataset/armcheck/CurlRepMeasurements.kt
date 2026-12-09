package com.repai.dataset.armcheck

import kotlin.math.floor
import kotlin.math.hypot

/** Descriptive sample statistics, not anatomical limits or a form assessment. */
data class MeasurementRange(
    val sampleCount: Int,
    val minimum: Double,
    val maximum: Double,
    val p10: Double,
    val p90: Double
) {
    val range: Double get() = maximum - minimum
    val robustRange: Double get() = p90 - p10
}

/**
 * Elbow minus selected shoulder in the processed image's pixel metric. The along
 * axis points from that shoulder to that hip; for torso vector (tx, ty), the
 * perpendicular axis points along (ty, -tx). Both coordinates are divided
 * by shoulder-to-hip length. These are 2D projected positions, not 3D travel.
 */
data class TorsoRelativeElbow(val alongTorso: Double, val perpendicularToTorso: Double)

data class CurlMeasurementSample(
    val observation: ArmObservation,
    val trackingIssue: String?,
    val timestampIssue: String?,
    val precedingGapMs: Long?,
    val elbowDegrees: Double?,
    val shoulderDegrees: Double?,
    val torsoRelativeElbow: TorsoRelativeElbow?
)

enum class MeasurementInsufficiency {
    EMPTY_CYCLE,
    PARTIAL_CYCLE,
    TOO_FEW_USABLE_SAMPLES,
    TRACKING_LOSS,
    INVALID_ANGLES,
    UNAVAILABLE_TORSO_GEOMETRY,
    INVALID_TIMESTAMPS,
    TIMESTAMP_GAP
}

data class CurlCycleMeasurements(
    val side: ActiveArm,
    /** The caller, not this measurement component, supplies the cycle boundary. */
    val completedBoundary: Boolean,
    val samples: List<CurlMeasurementSample>,
    /** Last minus first sample timestamp; null for empty or invalid time order. */
    val durationMs: Long?,
    val elbowDegrees: MeasurementRange?,
    val shoulderDegrees: MeasurementRange?,
    val elbowAlongTorso: MeasurementRange?,
    val elbowPerpendicularToTorso: MeasurementRange?,
    val lostTrackingSamples: Int,
    val longestLostTrackingRun: Int,
    /** Fraction of samples passing existing selected-arm tracking checks, not time coverage. */
    val trackingQualityFraction: Double?,
    /** Samples with valid time, tracking, both angles, and torso geometry / all samples. */
    val usableMeasurementFraction: Double?,
    val gapCount: Int,
    val largestGapMs: Long?,
    val insufficiencies: Set<MeasurementInsufficiency>
) {
    /** Complete observations do not imply correct form or a validated repetition. */
    val hasCompleteObservations: Boolean get() = insufficiencies.isEmpty()
}

/**
 * Pure Kotlin accumulator for an explicitly bounded cycle in capture or replay.
 * It neither detects repetitions nor changes counter state. The caller supplies
 * [maximumGapMs] as its capture continuity policy; no form thresholds are used.
 *
 * Extrema are unsmoothed extrema of usable observations. P10 and P90 use linear
 * interpolation at (n - 1) * p in sorted samples; their span is a descriptive
 * robust range, not a decision threshold. Each statistic reports its own sample
 * count. Statistics remain available for an insufficient/partial cycle and must
 * not be interpreted as its complete movement range.
 */
class CurlRepMeasurements(
    val side: ActiveArm,
    val maximumGapMs: Long,
    private val maximumSamples: Int = 2200
) {
    private val samples = mutableListOf<CurlMeasurementSample>()
    private var started = false
    private var lastAcceptedTimestamp: Long? = null

    init {
        require(maximumGapMs > 0) { "Maximum gap must be positive." }
        require(maximumSamples > 0) { "Sample limit must be positive." }
    }

    fun start() {
        check(!started) { "Finish the current cycle before starting another." }
        samples.clear()
        lastAcceptedTimestamp = null
        started = true
    }

    /** Additional caller tracking failures supplement the existing selected-arm checks. */
    fun append(observation: ArmObservation, trackingIssue: String? = null): CurlMeasurementSample {
        check(started) { "Start a cycle before appending samples." }
        check(samples.size < maximumSamples) { "Cycle sample limit reached." }
        val time = observation.timestampMs
        val previous = lastAcceptedTimestamp
        val timeIssue = when {
            time < 0 -> "negative_timestamp"
            previous != null && time <= previous -> "non_increasing_timestamp"
            else -> null
        }
        val gap = if (timeIssue == null && previous != null && time - previous > maximumGapMs) time - previous else null
        if (timeIssue == null) lastAcceptedTimestamp = time
        val issue = trackingIssue ?: ArmGeometry.qualityIssue(observation.landmarks, side)
        val angles = observation.pixelScaledAngles
        return CurlMeasurementSample(
            // Snapshot the collection; retain every raw physical-side value, including invalid data.
            observation.copy(landmarks = observation.landmarks.toList()), issue, timeIssue, gap,
            validAngle(side.elbow(angles)),
            validAngle(if (side == ActiveArm.LEFT) angles.leftShoulder else angles.rightShoulder),
            if (issue == null) torsoRelativeElbow(observation) else null
        ).also { samples.add(it) }
    }

    /** Ends this cycle and clears all accumulator state. Start explicitly for the next cycle. */
    fun finish(completed: Boolean): CurlCycleMeasurements {
        check(started) { "Start a cycle before finishing it." }
        val captured = samples.toList()
        val tracked = captured.filter { it.trackingIssue == null }
        val eligible = tracked.filter { it.timestampIssue == null }
        val usable = eligible.filter { it.elbowDegrees != null && it.shoulderDegrees != null && it.torsoRelativeElbow != null }
        val gaps = captured.mapNotNull { it.precedingGapMs }
        val insufficiencies = buildSet {
            if (captured.isEmpty()) add(MeasurementInsufficiency.EMPTY_CYCLE)
            if (!completed) add(MeasurementInsufficiency.PARTIAL_CYCLE)
            if (usable.size < 2) add(MeasurementInsufficiency.TOO_FEW_USABLE_SAMPLES)
            if (tracked.size != captured.size) add(MeasurementInsufficiency.TRACKING_LOSS)
            if (captured.any { it.elbowDegrees == null || it.shoulderDegrees == null }) add(MeasurementInsufficiency.INVALID_ANGLES)
            if (captured.any { it.torsoRelativeElbow == null }) add(MeasurementInsufficiency.UNAVAILABLE_TORSO_GEOMETRY)
            if (captured.any { it.timestampIssue != null }) add(MeasurementInsufficiency.INVALID_TIMESTAMPS)
            if (gaps.isNotEmpty()) add(MeasurementInsufficiency.TIMESTAMP_GAP)
        }
        var lostRun = 0
        var longestLostRun = 0
        captured.forEach {
            lostRun = if (it.trackingIssue == null) 0 else lostRun + 1
            longestLostRun = maxOf(longestLostRun, lostRun)
        }
        val result = CurlCycleMeasurements(
            side, completed, captured,
            if (captured.isEmpty() || MeasurementInsufficiency.INVALID_TIMESTAMPS in insufficiencies) null
            else captured.last().observation.timestampMs - captured.first().observation.timestampMs,
            range(eligible.mapNotNull { it.elbowDegrees }),
            range(eligible.mapNotNull { it.shoulderDegrees }),
            range(eligible.mapNotNull { it.torsoRelativeElbow?.alongTorso }),
            range(eligible.mapNotNull { it.torsoRelativeElbow?.perpendicularToTorso }),
            captured.size - tracked.size, longestLostRun,
            if (captured.isEmpty()) null else tracked.size.toDouble() / captured.size,
            if (captured.isEmpty()) null else usable.size.toDouble() / captured.size,
            gaps.size, gaps.maxOrNull(), insufficiencies
        )
        samples.clear()
        lastAcceptedTimestamp = null
        started = false
        return result
    }

    private fun validAngle(value: Double?): Double? = value?.takeIf { it.isFinite() && it in 0.0..180.0 }

    private fun torsoRelativeElbow(observation: ArmObservation): TorsoRelativeElbow? {
        val width = observation.geometry.processedWidth.toDouble()
        val height = observation.geometry.processedHeight.toDouble()
        if (width <= 0.0 || height <= 0.0) return null
        val points = observation.landmarks.associateBy { it.index }
        val shoulder = points[side.joints[0]] ?: return null
        val elbow = points[side.joints[1]] ?: return null
        val hip = points[side.joints[3]] ?: return null
        val sx = shoulder.x ?: return null; val sy = shoulder.y ?: return null
        val ex = ((elbow.x ?: return null) - sx) * width
        val ey = ((elbow.y ?: return null) - sy) * height
        val tx = ((hip.x ?: return null) - sx) * width
        val ty = ((hip.y ?: return null) - sy) * height
        val length = hypot(tx, ty)
        if (!length.isFinite() || length <= 0.0) return null
        val along = ((ex / length) * (tx / length) + (ey / length) * (ty / length))
        val perpendicular = ((ex / length) * (ty / length) - (ey / length) * (tx / length))
        return if (along.isFinite() && perpendicular.isFinite()) TorsoRelativeElbow(along, perpendicular) else null
    }

    private fun range(values: List<Double>): MeasurementRange? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        fun percentile(p: Double): Double {
            val position = (sorted.size - 1) * p
            val lower = floor(position).toInt()
            val upper = minOf(lower + 1, sorted.lastIndex)
            return sorted[lower] + (sorted[upper] - sorted[lower]) * (position - lower)
        }
        return MeasurementRange(sorted.size, sorted.first(), sorted.last(), percentile(0.1), percentile(0.9))
    }
}
