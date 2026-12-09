package com.repai.dataset.armcheck

import kotlin.math.abs
import kotlin.math.exp

/**
 * Provisional signal-processing settings, not exercise-form or medical thresholds.
 * These defaults need comparison with manually reviewed continuous recordings.
 */
data class CurlCycleObserverConfig(
    val minimumFlexionTravelDegrees: Double = 25.0,
    val minimumExtensionTravelDegrees: Double = 20.0,
    val reversalHysteresisDegrees: Double = 6.0,
    val directionConfirmationMs: Long = 150,
    val endpointStableMs: Long = 400,
    val endpointToleranceDegrees: Double = 3.0,
    val minimumCycleDurationMs: Long = 700,
    val maximumCycleDurationMs: Long = 20_000,
    val maximumFrameGapMs: Long = 500,
    val smoothingTimeConstantMs: Double = 100.0,
    val maximumAngularSpeedDegreesPerSecond: Double = 600.0
) {
    init {
        require(listOf(minimumFlexionTravelDegrees, minimumExtensionTravelDegrees,
            reversalHysteresisDegrees, endpointToleranceDegrees, smoothingTimeConstantMs,
            maximumAngularSpeedDegreesPerSecond).all { it.isFinite() && it > 0.0 })
        require(minimumFlexionTravelDegrees <= 180.0 && minimumExtensionTravelDegrees <= 180.0)
        require(endpointToleranceDegrees < reversalHysteresisDegrees)
        require(reversalHysteresisDegrees < minOf(minimumFlexionTravelDegrees, minimumExtensionTravelDegrees))
        require(directionConfirmationMs > 0 && endpointStableMs > 0 && maximumFrameGapMs > 0)
        require(minimumCycleDurationMs > 0 && maximumCycleDurationMs > minimumCycleDurationMs)
    }
}

enum class CurlCycleObservationStatus { COMPLETED, INTERRUPTED, INCOMPLETE }
enum class CurlCycleEndpointEvidence { STABLE_ENDPOINT, SUSTAINED_REVERSAL, NOT_CONFIRMED }

/**
 * Immutable observations of projected motion. A completed observation is not a form verdict.
 * sampleCount/max gap describe accepted supporting input through confirmedAtMs, including
 * any samples used to confirm a reversal after the measured endpoint at endMs.
 */
data class CurlCycleObservation(
    val status: CurlCycleObservationStatus,
    val reason: String?,
    val startMs: Long,
    val flexionPeakMs: Long,
    val endMs: Long,
    val confirmedAtMs: Long,
    val startExtensionDegrees: Double,
    val minimumElbowDegrees: Double,
    val endExtensionDegrees: Double?,
    val flexionTravelDegrees: Double,
    val extensionTravelDegrees: Double?,
    val sampleCount: Int,
    val maximumSampleGapMs: Long,
    val startEvidence: CurlCycleEndpointEvidence,
    val endEvidence: CurlCycleEndpointEvidence
)

/**
 * Independent observer; never calls, changes, or increments SelectedArmCounter.
 *
 * Supply RAW selected-arm elbow angles. This class applies its own elapsed-time EMA;
 * do not feed it a second smoothed stream. Extrema, counters and a bounded endpoint
 * stability window are retained. The window holds at most endpointStableMs + 1
 * distinct integer-millisecond samples. No video, landmarks or unbounded frame
 * buffer is retained here.
 *
 * Starts require an observed stable endpoint, or an observed extension followed by
 * a sustained flexion reversal. Leading fragments are therefore discarded. Endpoints
 * do not require a particular absolute angle, nor a return to the initial angle.
 * Confirmation may lag the measured endpoint. A long mid-extension pause can resemble
 * an endpoint; angle-only data cannot establish intent, view validity or physical form.
 *
 * Bad quality, invalid angles, implausible jumps and long gaps interrupt active cycles.
 * Duplicate/backward timestamps are ignored without advancing any signal state.
 * finish() reports an unfinished observation when applicable; it NEVER completes one.
 */
class CurlCycleObserver(val config: CurlCycleObserverConfig = CurlCycleObserverConfig()) {
    private data class Sample(val time: Long, val angle: Double)
    private enum class Phase { SEEKING, ARMED, FLEXING, RETURNING, FINISHED }

    private class StableWindow(private val tolerance: Double, private val durationMs: Long) {
        private val samples = ArrayDeque<Sample>()
        private val minima = ArrayDeque<Sample>()
        private val maxima = ArrayDeque<Sample>()
        fun clear() { samples.clear(); minima.clear(); maxima.clear() }
        private fun removeFirst() {
            val removed = samples.removeFirst()
            if (minima.first().time == removed.time) minima.removeFirst()
            if (maxima.first().time == removed.time) maxima.removeFirst()
        }
        fun add(sample: Sample) {
            samples.addLast(sample)
            while (minima.isNotEmpty() && minima.last().angle >= sample.angle) minima.removeLast()
            while (maxima.isNotEmpty() && maxima.last().angle <= sample.angle) maxima.removeLast()
            minima.addLast(sample)
            maxima.addLast(sample)
            // Preserve the valid recent suffix instead of restarting the whole window.
            while (maxima.first().angle - minima.first().angle > tolerance) removeFirst()
            // Keep one sample at/before the duration boundary so elapsed coverage is
            // demonstrable even when frame intervals do not divide the duration.
            val cutoff = sample.time - durationMs
            while (samples.size > 1 && samples[1].time <= cutoff) {
                removeFirst()
            }
        }
        fun confirmed(sample: Sample, duration: Long): Boolean =
            samples.size >= 3 && sample.time - samples.first().time >= duration
    }

    private var phase = Phase.SEEKING
    private var lastTimestamp: Long? = null
    private var previousRaw: Double? = null
    private var smoothed: Double? = null
    private var lastGood: Sample? = null
    private val stable = StableWindow(config.endpointToleranceDegrees, config.endpointStableMs)
    private var seekingLow: Sample? = null
    private var seekingHigh: Sample? = null
    private var seekingFallMinimum: Sample? = null
    private var seekingHighSamples = 0
    private var seekingHighMaxGap = 0L
    private var anchor: Sample? = null
    private var minimum: Sample? = null
    private var returnedPeak: Sample? = null
    private var startEvidence = CurlCycleEndpointEvidence.NOT_CONFIRMED
    private var directionSince: Long? = null
    private var samplesSinceAnchor = 0
    private var maxGapSinceAnchor = 0L
    private var samplesSinceReturnPeak = 0
    private var maxGapSinceReturnPeak = 0L
    private var returnFallMinimum: Sample? = null

    /** Most recent rejected input reason; null after the next accepted input. */
    var lastInputIssue: String? = null
        private set

    val isActive: Boolean get() = phase == Phase.FLEXING || phase == Phase.RETURNING
    val isArmed: Boolean get() = phase == Phase.ARMED || isActive

    /** Accepted EMA angle for dependent measurement components; null on rejected input. */
    val latestAcceptedElbowDegrees: Double?
        get() = if (lastInputIssue == null) lastGood?.angle else null

    fun advance(timestampMs: Long, selectedElbowDegrees: Double?, qualityIssue: String? = null): CurlCycleObservation? {
        check(phase != Phase.FINISHED) { "Observer has finished; create a new observer for a new set." }
        val previousTime = lastTimestamp
        if (timestampMs < 0 || (previousTime != null && timestampMs <= previousTime)) {
            lastInputIssue = "non_increasing_timestamp"
            return null
        }
        val gap = previousTime?.let { timestampMs - it } ?: 0L
        lastTimestamp = timestampMs
        val inputIssue = qualityIssue ?: when {
            selectedElbowDegrees == null || !selectedElbowDegrees.isFinite() || selectedElbowDegrees !in 0.0..180.0 -> "invalid_selected_angle"
            gap > config.maximumFrameGapMs -> "sample_gap"
            previousRaw != null && gap > 0 && abs(selectedElbowDegrees - previousRaw!!) * 1000.0 / gap > config.maximumAngularSpeedDegreesPerSecond -> "implausible_angle_jump"
            else -> null
        }
        if (inputIssue != null) {
            lastInputIssue = inputIssue
            val interrupted = observation(CurlCycleObservationStatus.INTERRUPTED, inputIssue,
                timestampMs, CurlCycleEndpointEvidence.NOT_CONFIRMED)
            clearSignal()
            // The first frame after a gap is deliberately not used to bridge or seed a cycle.
            return interrupted
        }
        lastInputIssue = null
        val raw = selectedElbowDegrees!!
        val filtered = smoothed?.let { it + (1.0 - exp(-gap / config.smoothingTimeConstantMs)) * (raw - it) } ?: raw
        previousRaw = raw
        smoothed = filtered
        val sample = Sample(timestampMs, filtered)
        lastGood = sample
        if (anchor != null) {
            samplesSinceAnchor++
            maxGapSinceAnchor = maxOf(maxGapSinceAnchor, gap)
        }
        if (isActive && timestampMs - anchor!!.time > config.maximumCycleDurationMs) {
            val timedOut = observation(CurlCycleObservationStatus.INCOMPLETE, "cycle_timeout",
                timestampMs, CurlCycleEndpointEvidence.NOT_CONFIRMED)
            clearSignal()
            return timedOut
        }
        return when (phase) {
            Phase.SEEKING -> { seekEndpoint(sample, gap); null }
            Phase.ARMED -> { awaitFlexion(sample); null }
            Phase.FLEXING -> { followFlexion(sample); null }
            Phase.RETURNING -> followExtension(sample, gap)
            Phase.FINISHED -> error("Unreachable")
        }
    }

    /** Idempotent stopping; an unfinished fragment is never promoted to COMPLETED. */
    fun finish(): CurlCycleObservation? {
        if (phase == Phase.FINISHED) return null
        val unfinished = observation(CurlCycleObservationStatus.INCOMPLETE, "stopped_before_endpoint",
            lastTimestamp ?: 0L, CurlCycleEndpointEvidence.NOT_CONFIRMED)
        clearSignal()
        phase = Phase.FINISHED
        return unfinished
    }

    private fun seekEndpoint(sample: Sample, gap: Long) {
        stable.add(sample)
        if (stable.confirmed(sample, config.endpointStableMs)) {
            arm(sample, CurlCycleEndpointEvidence.STABLE_ENDPOINT)
            return
        }
        val low = seekingLow
        if (low == null || sample.angle < low.angle) {
            seekingLow = sample
            seekingHigh = sample
            seekingFallMinimum = sample
            seekingHighSamples = 1
            seekingHighMaxGap = 0
            directionSince = null
        } else if (seekingHigh == null || sample.angle >= seekingHigh!!.angle) {
            seekingHigh = sample
            seekingFallMinimum = sample
            seekingHighSamples = 1
            seekingHighMaxGap = 0
            directionSince = null
        } else {
            seekingHighSamples++
            seekingHighMaxGap = maxOf(seekingHighMaxGap, gap)
            if (sample.angle < seekingFallMinimum!!.angle) seekingFallMinimum = sample
        }
        val high = seekingHigh!!
        if (high.angle - seekingLow!!.angle >= config.minimumExtensionTravelDegrees &&
            high.angle - sample.angle >= config.reversalHysteresisDegrees) {
            if (confirmedDirection(sample.time)) {
                arm(high, CurlCycleEndpointEvidence.SUSTAINED_REVERSAL)
                minimum = seekingFallMinimum!!
                phase = Phase.FLEXING
                samplesSinceAnchor = seekingHighSamples
                maxGapSinceAnchor = seekingHighMaxGap
            }
        } else directionSince = null
    }

    private fun arm(sample: Sample, evidence: CurlCycleEndpointEvidence) {
        anchor = sample
        minimum = sample
        returnedPeak = null
        startEvidence = evidence
        samplesSinceAnchor = 1
        maxGapSinceAnchor = 0
        directionSince = null
        stable.clear()
        phase = Phase.ARMED
    }

    private fun awaitFlexion(sample: Sample) {
        if (sample.angle >= anchor!!.angle) {
            arm(sample, startEvidence)
            return
        }
        if (sample.angle < minimum!!.angle) minimum = sample
        if (anchor!!.angle - sample.angle >= config.reversalHysteresisDegrees) {
            if (confirmedDirection(sample.time)) {
                phase = Phase.FLEXING
                directionSince = null
                stable.clear()
            }
        } else directionSince = null
    }

    private fun followFlexion(sample: Sample) {
        if (sample.angle <= minimum!!.angle) {
            minimum = sample
            directionSince = null
        }
        val sufficientFlexion = anchor!!.angle - minimum!!.angle >= config.minimumFlexionTravelDegrees
        if (sufficientFlexion && sample.angle - minimum!!.angle >= config.reversalHysteresisDegrees) {
            if (confirmedDirection(sample.time)) {
                phase = Phase.RETURNING
                returnedPeak = sample
                samplesSinceReturnPeak = 1
                maxGapSinceReturnPeak = 0
                returnFallMinimum = sample
                directionSince = null
                stable.clear()
                stable.add(sample)
            }
        } else directionSince = null

        // A small wobble returning to its starting hold is not an observed curl.
        if (!sufficientFlexion && sample.angle >= anchor!!.angle - config.endpointToleranceDegrees) {
            stable.add(sample)
            if (stable.confirmed(sample, config.endpointStableMs)) arm(sample, CurlCycleEndpointEvidence.STABLE_ENDPOINT)
        } else if (!sufficientFlexion) stable.clear()
    }

    private fun followExtension(sample: Sample, gap: Long): CurlCycleObservation? {
        samplesSinceReturnPeak++
        maxGapSinceReturnPeak = maxOf(maxGapSinceReturnPeak, gap)
        if (sample.angle >= returnedPeak!!.angle) {
            returnedPeak = sample
            samplesSinceReturnPeak = 1
            maxGapSinceReturnPeak = 0
            returnFallMinimum = sample
            directionSince = null
        } else if (sample.angle < (returnFallMinimum?.angle ?: Double.POSITIVE_INFINITY)) {
            returnFallMinimum = sample
        }
        stable.add(sample)
        val enoughReturn = returnedPeak!!.angle - minimum!!.angle >= config.minimumExtensionTravelDegrees
        if (enoughReturn && stable.confirmed(sample, config.endpointStableMs)) {
            val completed = complete(sample.time, CurlCycleEndpointEvidence.STABLE_ENDPOINT)
            arm(returnedPeak!!, CurlCycleEndpointEvidence.STABLE_ENDPOINT)
            return completed
        }
        if (enoughReturn && returnedPeak!!.angle - sample.angle >= config.reversalHysteresisDegrees) {
            if (confirmedDirection(sample.time)) {
                val nextAnchor = returnedPeak!!
                val nextMinimum = returnFallMinimum!!
                val nextSamples = samplesSinceReturnPeak
                val nextGap = maxGapSinceReturnPeak
                val completed = complete(sample.time, CurlCycleEndpointEvidence.SUSTAINED_REVERSAL)
                arm(nextAnchor, CurlCycleEndpointEvidence.SUSTAINED_REVERSAL)
                minimum = nextMinimum
                samplesSinceAnchor = nextSamples
                maxGapSinceAnchor = nextGap
                phase = Phase.FLEXING
                return completed
            }
        } else directionSince = null
        // An inadequate return followed by renewed flexion is one unresolved attempt,
        // not two completed cycles. Retain the deeper minimum for descriptive evidence.
        if (!enoughReturn && sample.angle < minimum!!.angle) {
            minimum = sample
            returnedPeak = null
            phase = Phase.FLEXING
            directionSince = null
            stable.clear()
        }
        return null
    }

    private fun complete(confirmedAt: Long, evidence: CurlCycleEndpointEvidence): CurlCycleObservation {
        val duration = returnedPeak!!.time - anchor!!.time
        val validDuration = duration >= config.minimumCycleDurationMs
        return observation(
            if (validDuration) CurlCycleObservationStatus.COMPLETED else CurlCycleObservationStatus.INCOMPLETE,
            if (validDuration) null else "cycle_too_short", confirmedAt, evidence)!!
    }

    private fun observation(status: CurlCycleObservationStatus, reason: String?, confirmedAt: Long,
                            evidence: CurlCycleEndpointEvidence): CurlCycleObservation? {
        if (!isActive) return null
        val start = anchor!!
        val bottom = minimum!!
        val endpoint = returnedPeak
        val endTime = if (evidence == CurlCycleEndpointEvidence.NOT_CONFIRMED) lastGood!!.time else endpoint?.time ?: lastGood!!.time
        return CurlCycleObservation(status, reason, start.time, bottom.time,
            endTime, confirmedAt, start.angle, bottom.angle,
            endpoint?.angle, (start.angle - bottom.angle).coerceAtLeast(0.0),
            endpoint?.let { (it.angle - bottom.angle).coerceAtLeast(0.0) }, samplesSinceAnchor,
            maxGapSinceAnchor, startEvidence, evidence)
    }

    private fun confirmedDirection(time: Long): Boolean {
        if (directionSince == null) directionSince = time
        return time - directionSince!! >= config.directionConfirmationMs
    }

    private fun clearSignal() {
        phase = Phase.SEEKING
        previousRaw = null; smoothed = null; lastGood = null
        seekingLow = null; seekingHigh = null
        seekingFallMinimum = null; seekingHighSamples = 0; seekingHighMaxGap = 0
        anchor = null; minimum = null; returnedPeak = null
        directionSince = null; returnFallMinimum = null
        samplesSinceAnchor = 0; maxGapSinceAnchor = 0
        samplesSinceReturnPeak = 0; maxGapSinceReturnPeak = 0
        startEvidence = CurlCycleEndpointEvidence.NOT_CONFIRMED
        stable.clear()
    }
}
