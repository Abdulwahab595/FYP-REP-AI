package com.repai.dataset.armcheck

import kotlin.math.hypot

enum class CurlIssueState { PRESENT, NOT_OBSERVED, UNKNOWN }
enum class CurlAssessmentView { SUPPORTED_SIDE_VIEW, UNVERIFIED, UNSUITABLE }
data class CurlIssueResult(val state: CurlIssueState, val reason: String)

/** Heuristic development margins, NOT learned, clinical, or population-validated limits. */
data class CurlFormProfile(
    val id: String = "development-margins-v2-per-issue-quality",
    val extensionIssueAtOrBelow: Double = 150.0,
    val extensionClearAtOrAbove: Double = 160.0,
    val shoulderMotionClearAtOrBelow: Double = 8.0,
    val shoulderMotionIssueAtOrAbove: Double = 20.0,
    val elbowSpreadClearAtOrBelow: Double = 0.10,
    val elbowSpreadIssueAtOrAbove: Double = 0.18,
    val minimumJointVisibility: Double = 0.8,
    val minimumJointPresence: Double = 0.8,
    val minimumSamples: Int = 10,
    val minimumDurationMs: Long = 700,
    val maximumGapMs: Long = 500
) {
    init {
        require(listOf(extensionIssueAtOrBelow, extensionClearAtOrAbove,
            shoulderMotionClearAtOrBelow, shoulderMotionIssueAtOrAbove,
            elbowSpreadClearAtOrBelow, elbowSpreadIssueAtOrAbove,
            minimumJointVisibility, minimumJointPresence).all { it.isFinite() })
        require(0.0 <= extensionIssueAtOrBelow && extensionIssueAtOrBelow < extensionClearAtOrAbove && extensionClearAtOrAbove <= 180.0)
        require(0.0 <= shoulderMotionClearAtOrBelow && shoulderMotionClearAtOrBelow < shoulderMotionIssueAtOrAbove && shoulderMotionIssueAtOrAbove <= 180.0)
        require(0.0 <= elbowSpreadClearAtOrBelow && elbowSpreadClearAtOrBelow < elbowSpreadIssueAtOrAbove)
        require(minimumJointVisibility in 0.0..1.0 && minimumJointPresence in 0.0..1.0)
        require(minimumSamples >= 3 && minimumDurationMs > 0 && maximumGapMs > 0)
    }
}

data class CurlFormResult(
    val cycleId: Int,
    val profile: CurlFormProfile,
    val incompleteExtension: CurlIssueResult,
    val elbowMovement: CurlIssueResult
) {
    val profileId: String get() = profile.id
    /** One target-specific cue; absence is never an overall correct-form verdict. */
    val correction: String? get() = when {
        incompleteExtension.state == CurlIssueState.PRESENT -> "Lower the weight a little further with control."
        elbowMovement.state == CurlIssueState.PRESENT -> "Keep your upper arm steady by your side."
        else -> null
    }
}

/**
 * Pure two-issue assessment. Caller must supply the actual finalized cycle window,
 * the selected physical arm, and explicit view eligibility. It must not infer view
 * eligibility from pose confidence alone. Return observations have no arm/session
 * field: the caller must keep the return and measurements from the SAME capture
 * stream. The side check below catches only measurement-side mismatches.
 * These rules are a prototype baseline,
 * not a custom-trained form model. Each error has an independent uncertainty band.
 */
class CurlFormAssessor(val profile: CurlFormProfile = CurlFormProfile()) {
    fun assess(selectedArm: ActiveArm, returned: CurlReturnAssessment,
               measurements: CurlCycleMeasurements?,
               view: CurlAssessmentView = CurlAssessmentView.UNVERIFIED): CurlFormResult {
        fun unknown(reason: String): CurlFormResult {
            val issue = CurlIssueResult(CurlIssueState.UNKNOWN, reason)
            return CurlFormResult(returned.cycleId, profile, issue, issue)
        }
        if (view != CurlAssessmentView.SUPPORTED_SIDE_VIEW) return unknown("view_not_verified")
        if (returned.status != ReturnAssessmentStatus.RESOLVED) return unknown("return_unresolved")
        val angle = returned.returnAngleDegrees
        val end = returned.returnTimestampMs
        val cycle = returned.observedCycle
        if (angle == null || !angle.isFinite() || angle !in 0.0..180.0 || end == null || returned.cycleId <= 0 ||
            cycle.status != CurlCycleObservationStatus.COMPLETED ||
            cycle.startMs >= cycle.flexionPeakMs || cycle.flexionPeakMs >= end || end > returned.finalizedAtMs) {
            return unknown("invalid_return_evidence")
        }
        val measured = measurements ?: return unknown("missing_measurements")
        if (measured.side != selectedArm) return unknown("selected_arm_mismatch")
        val samples = measured.samples
        if (!measured.completedBoundary || !measured.hasCompleteObservations ||
            measured.trackingQualityFraction != 1.0 || measured.usableMeasurementFraction != 1.0) return unknown("incomplete_measurements")
        if (samples.size < profile.minimumSamples || end - cycle.startMs < profile.minimumDurationMs) return unknown("insufficient_samples")
        if (samples.first().observation.timestampMs != cycle.startMs || samples.last().observation.timestampMs != end ||
            measured.durationMs != end - cycle.startMs) return unknown("measurement_window_mismatch")
        if (samples.zipWithNext().any { (a, b) ->
                b.observation.timestampMs - a.observation.timestampMs !in 1..profile.maximumGapMs
            }) return unknown("measurement_time_gap")
        if (samples.any { it.trackingIssue != null || it.timestampIssue != null || it.precedingGapMs != null }) return unknown("invalid_samples")
        val geometry = samples.first().observation.geometry
        if (samples.any { it.observation.geometry != geometry }) return unknown("geometry_changed")
        for (sample in samples) {
            if (ArmGeometry.qualityIssue(sample.observation.landmarks, selectedArm) != null) return unknown("tracking_quality_low")

        }
        fun hasStrongEvidence(jointIds: List<Int>): Boolean = samples.all { sample ->
            val points = sample.observation.landmarks.associateBy { it.index }
            jointIds.all { id ->
                points[id]?.let { point ->
                    val visibility = point.visibility; val presence = point.presence
                    visibility != null && presence != null && visibility.isFinite() && presence.isFinite() &&
                        visibility in profile.minimumJointVisibility..1.0 && presence in profile.minimumJointPresence..1.0
                } ?: false
            }
        }
        // Cycle validity and basic selected-arm tracking above remain shared.
        // Apply the stricter form gate to the joints used by EACH measurement:
        // wrist uncertainty can invalidate extension without erasing reliable
        // shoulder/elbow/hip evidence of upper-arm movement. No samples are dropped.
        val extensionQuality = hasStrongEvidence(selectedArm.joints)
        val movementQuality = hasStrongEvidence(selectedArm.joints.filterIndexed { index, _ -> index != 2 })
        val extension = when {
            !extensionQuality -> CurlIssueResult(CurlIssueState.UNKNOWN, "tracking_quality_low")
            angle <= profile.extensionIssueAtOrBelow -> CurlIssueResult(CurlIssueState.PRESENT, "return_extension_short")
            angle >= profile.extensionClearAtOrAbove -> CurlIssueResult(CurlIssueState.NOT_OBSERVED, "no_clear_extension_shortfall")
            else -> CurlIssueResult(CurlIssueState.UNKNOWN, "extension_borderline")
        }
        // Combine two projected axes so large along-torso motion cannot be called clear.
        // This is a robust spread proxy, not a path length or 3D anatomical displacement.
        val shoulder = validRange(measured.shoulderDegrees, samples.size, angular = true)
        val along = validRange(measured.elbowAlongTorso, samples.size)
        val perpendicular = validRange(measured.elbowPerpendicularToTorso, samples.size)
        val movement = if (!movementQuality) {
            CurlIssueResult(CurlIssueState.UNKNOWN, "tracking_quality_low")
        } else if (shoulder == null || along == null || perpendicular == null) {
            CurlIssueResult(CurlIssueState.UNKNOWN, "missing_movement_statistics")
        } else {
            val spread = hypot(along.robustRange, perpendicular.robustRange)
            when {
                shoulder.robustRange >= profile.shoulderMotionIssueAtOrAbove && spread >= profile.elbowSpreadIssueAtOrAbove ->
                    CurlIssueResult(CurlIssueState.PRESENT, "upper_arm_movement_observed")
                shoulder.robustRange <= profile.shoulderMotionClearAtOrBelow && spread <= profile.elbowSpreadClearAtOrBelow ->
                    CurlIssueResult(CurlIssueState.NOT_OBSERVED, "no_clear_upper_arm_movement")
                else -> CurlIssueResult(CurlIssueState.UNKNOWN, "movement_borderline_or_disagrees")
            }
        }
        return CurlFormResult(returned.cycleId, profile, extension, movement)
    }

    private fun validRange(value: MeasurementRange?, count: Int, angular: Boolean = false): MeasurementRange? =
        value?.takeIf {
            it.sampleCount == count && listOf(it.minimum, it.p10, it.p90, it.maximum).all { x -> x.isFinite() } &&
                it.minimum <= it.p10 && it.p10 <= it.p90 && it.p90 <= it.maximum &&
                (!angular || (it.minimum >= 0.0 && it.maximum <= 180.0))
        }
}
