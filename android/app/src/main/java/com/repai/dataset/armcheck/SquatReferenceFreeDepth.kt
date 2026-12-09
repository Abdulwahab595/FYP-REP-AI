package com.repai.dataset.armcheck

import kotlin.math.asin

data class SquatDepthRuleInfo(
    val id: String,
    val sourceRuleSha256: String,
    val reachedMaximumDegrees: Double,
    val shallowMinimumDegrees: Double,
    val maximumBottomGapMs: Long,
    val assessmentMethod: String = "projected_thigh_geometry",
    val referenceRepsRequired: Int = 0
)

data class SquatReferenceFreeDecision(
    val bottom: SquatThighInput,
    val thighDegreesAboveHorizontal: Double?,
    val result: SquatDepthScore
)

/** Frozen side-view rule from the two-person video pilot. Angles are projected
 * image geometry. This check assesses squat depth and does not fit a classifier.
 */
object SquatReferenceFreeDepth {
    const val FEATURE = "selected_leg_bottom_thigh_median_without_reference_reps"
    val info = SquatDepthRuleInfo(
        id = "reference-free-side-view-thigh-rule-pilot-v1",
        sourceRuleSha256 = "f62aee20d7a588f7fc406005219413548dda7cc82cd8f59d37c9b28099f2961f",
        reachedMaximumDegrees = 12.0,
        shallowMinimumDegrees = 18.0,
        maximumBottomGapMs = 200
    )

    fun assess(bottom: SquatThighInput, viewConfirmed: Boolean): SquatReferenceFreeDecision {
        val value = bottom.thighMedian
        val reason = when {
            !viewConfirmed -> "side_view_not_confirmed"
            !bottom.eligible -> bottom.reason ?: "measurement_quality_uncertain"
            value == null || !value.isFinite() || value !in -1.0..1.0 -> "invalid_thigh_feature"
            bottom.supportTimesMs.size < SquatCoachSettings.MINIMUM_RELIABLE_BOTTOM_SAMPLES -> "bottom_not_reliably_observed"
            bottom.supportTimesMs.zipWithNext().any { (a, b) -> b <= a || b - a > info.maximumBottomGapMs } -> "bottom_tracking_gap"
            else -> null
        }
        if (reason != null) {
            return SquatReferenceFreeDecision(bottom, null, SquatDepthScore(SquatDepthState.UNKNOWN, null, reason))
        }
        val degrees = Math.toDegrees(asin(checkNotNull(value)))
        val state = when {
            degrees <= info.reachedMaximumDegrees -> SquatDepthState.REFERENCE_DEPTH
            degrees >= info.shallowMinimumDegrees -> SquatDepthState.SHALLOW
            else -> SquatDepthState.UNKNOWN
        }
        val resultReason = if (state == SquatDepthState.UNKNOWN) "depth_boundary_uncertain" else "side_view_geometric_depth"
        return SquatReferenceFreeDecision(bottom, degrees, SquatDepthScore(state, null, resultReason))
    }
}
