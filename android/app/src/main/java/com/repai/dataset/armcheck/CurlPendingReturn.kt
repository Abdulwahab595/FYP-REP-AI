package com.repai.dataset.armcheck

enum class ReturnAssessmentStatus { RESOLVED, UNKNOWN }
enum class CurlSetEnd { EXPLICIT_SET_END, AUTOMATIC_STOP, INTERRUPTED }
enum class CurlFinishState { READY, SETTLE_RETURN, TRACKING_UNAVAILABLE, UNFINISHED_MOVEMENT, NO_PENDING_RETURN, FINISHED }

/** Return measurement only: RESOLVED does not mean correct exercise form. */
data class CurlReturnAssessment(
    val cycleId: Int,
    val observedCycle: CurlCycleObservation,
    val status: ReturnAssessmentStatus,
    val reason: String,
    val returnAngleDegrees: Double?,
    val returnTimestampMs: Long?,
    val finalizedAtMs: Long
)

data class CurlReturnStep(
    val observedCycle: CurlCycleObservation?,
    val finalized: List<CurlReturnAssessment>
)

/**
 * Keeps stable-endpoint observations provisional until the next sustained flexion
 * establishes the return, or the user explicitly ends the set while freshly stable.
 * A timed pause alone NEVER resolves a return for feedback. Continued lowering can
 * extend the measured return without creating another repetition.
 *
 * Call advance for every selected-arm observation, with RAW pixel-scaled elbow angle
 * and the same quality/view issue used by capture. The observer owns smoothing;
 * this component consumes its accepted EMA and does not smooth it a second time.
 * Counts are observations, separate from immutable, exactly-once assessments.
 * No form thresholds, classifier, UI, or automatic eight-rep stop are implemented.
 */
class CurlPendingReturn(val config: CurlCycleObserverConfig = CurlCycleObserverConfig()) {
    private data class Sample(val time: Long, val angle: Double)
    private data class Pending(
        val id: Int, val cycle: CurlCycleObservation,
        var peak: Sample, var fallingSince: Long? = null
    )

    private val observer = CurlCycleObserver(config)
    // At most endpointStableMs + 1 samples (distinct integer-millisecond times).
    private val recent = ArrayDeque<Sample>()
    private var pending: Pending? = null
    private var lastTimestamp: Long? = null
    private var finished = false
    var observedCompletedCycles = 0
        private set
    val hasPendingReturn: Boolean get() = pending != null
    val isArmed: Boolean get() = observer.isArmed
    val lastInputIssue: String? get() = observer.lastInputIssue

    fun advance(timestampMs: Long, rawElbowDegrees: Double?, qualityIssue: String? = null): CurlReturnStep {
        check(!finished) { "Set has ended; create a new pending-return component." }
        val event = observer.advance(timestampMs, rawElbowDegrees, qualityIssue)
        val issue = observer.lastInputIssue
        // Rejected order must not advance either component's evidence or timers.
        if (issue == "non_increasing_timestamp") return CurlReturnStep(null, emptyList())
        lastTimestamp = timestampMs
        val outputs = mutableListOf<CurlReturnAssessment>()
        val angle = observer.latestAcceptedElbowDegrees
        if (issue != null || angle == null) {
            finalizePending(ReturnAssessmentStatus.UNKNOWN, issue ?: "missing_angle", timestampMs)?.let(outputs::add)
            recent.clear()
            return CurlReturnStep(event, outputs)
        }
        val sample = Sample(timestampMs, angle)
        recent.addLast(sample)
        val cutoff = timestampMs - config.endpointStableMs
        while (recent.size > 1 && recent[1].time <= cutoff) recent.removeFirst()

        pending?.let { current ->
            when {
                angle >= current.peak.angle -> {
                    current.peak = sample
                    current.fallingSince = null
                }
                current.peak.angle - angle >= config.reversalHysteresisDegrees -> {
                    if (current.fallingSince == null) current.fallingSince = timestampMs
                    if (timestampMs - current.fallingSince!! >= config.directionConfirmationMs) {
                        finalizePending(ReturnAssessmentStatus.RESOLVED, "next_flexion", timestampMs)?.let(outputs::add)
                    }
                }
                else -> current.fallingSince = null
            }
        }
        if (event?.status == CurlCycleObservationStatus.COMPLETED) {
            // Defensive: do not silently replace an unresolved earlier observation.
            finalizePending(ReturnAssessmentStatus.UNKNOWN, "superseded_without_confirmed_return", timestampMs)?.let(outputs::add)
            observedCompletedCycles++
            val endpoint = event.endExtensionDegrees
            check(endpoint != null && event.endEvidence != CurlCycleEndpointEvidence.NOT_CONFIRMED)
            pending = Pending(observedCompletedCycles, event, Sample(event.endMs, endpoint))
            if (event.endEvidence == CurlCycleEndpointEvidence.SUSTAINED_REVERSAL) {
                finalizePending(ReturnAssessmentStatus.RESOLVED, "next_flexion", timestampMs)?.let(outputs::add)
            } else if (angle > endpoint) {
                pending!!.peak = sample
            }
        }
        return CurlReturnStep(event, outputs)
    }

    /** Read-only readiness for an explicit stop, never an automatic assessment.
     * Recent stability is distinct from retaining an earlier maximum. A small
     * settled drift below that maximum is allowed; a possible new flexion is not.
     * Use the SAME timebase as advance, including elapsed time without frames.
     */
    fun finishState(timestampMs: Long): CurlFinishState {
        if (finished) return CurlFinishState.FINISHED
        require(timestampMs >= 0 && (lastTimestamp == null || timestampMs >= lastTimestamp!!))
        val last = recent.lastOrNull()
        if (last == null || timestampMs - last.time > config.maximumFrameGapMs)
            return CurlFinishState.TRACKING_UNAVAILABLE
        if (observer.isActive) return CurlFinishState.UNFINISHED_MOVEMENT
        val current = pending ?: return CurlFinishState.NO_PENDING_RETURN
        val stable = recent.size >= 3 && last.time - recent.first().time >= config.endpointStableMs &&
            recent.maxOf { it.angle } - recent.minOf { it.angle } <= config.endpointToleranceDegrees
        return if (stable && current.fallingSince == null) CurlFinishState.READY else CurlFinishState.SETTLE_RETURN
    }

    /**
     * Only an explicit set-end declaration can resolve the last stable return.
     * Automatic target/time stops and interruptions leave it unknown. Stop never
     * creates a completed cycle; an unfinished observer event is returned separately.
     * The caller must provide the SAME monotonic timebase as advance, including any
     * elapsed delay without frames, so a stale preview cannot certify a return.
     */
    fun finish(timestampMs: Long, end: CurlSetEnd): CurlReturnStep {
        if (finished) return CurlReturnStep(null, emptyList())
        require(timestampMs >= 0 && (lastTimestamp == null || timestampMs >= lastTimestamp!!))
        val readiness = finishState(timestampMs)
        val unfinished = observer.finish()
        val reason = when {
            end != CurlSetEnd.EXPLICIT_SET_END -> if (end == CurlSetEnd.AUTOMATIC_STOP) "automatic_stop_unresolved" else "interrupted"
            readiness == CurlFinishState.TRACKING_UNAVAILABLE -> "stale_or_missing_return"
            readiness != CurlFinishState.READY -> "return_not_settled"
            else -> "explicit_set_end_with_stable_return"
        }
        val status = if (reason == "explicit_set_end_with_stable_return") ReturnAssessmentStatus.RESOLVED else ReturnAssessmentStatus.UNKNOWN
        val result = finalizePending(status, reason, timestampMs)
        recent.clear()
        finished = true
        return CurlReturnStep(unfinished, listOfNotNull(result))
    }

    private fun finalizePending(status: ReturnAssessmentStatus, reason: String, time: Long): CurlReturnAssessment? {
        val current = pending ?: return null
        pending = null
        return CurlReturnAssessment(current.id, current.cycle, status, reason,
            if (status == ReturnAssessmentStatus.RESOLVED) current.peak.angle else null,
            if (status == ReturnAssessmentStatus.RESOLVED) current.peak.time else null, time)
    }
}
