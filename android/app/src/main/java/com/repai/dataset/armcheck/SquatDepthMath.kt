package com.repai.dataset.armcheck

import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor

/** Portable learned arithmetic. Camera/rep quality must be checked by the caller.
 * The live preview supplies the frozen feature/quality contract. Reference depth means
 * the training category, not a verdict on all aspects of exercise technique.
 */
data class SquatDepthParameters(
    val mean: Double, val scale: Double, val coefficient: Double, val intercept: Double,
    val scoreMargin: Double = 0.8
) {
    init {
        require(listOf(mean, scale, coefficient, intercept, scoreMargin).all { it.isFinite() })
        require(scale > 0 && coefficient > 0 && scoreMargin > .5 && scoreMargin < 1)
    }
}

enum class SquatDepthState { REFERENCE_DEPTH, SHALLOW, UNKNOWN }
data class SquatDepthScore(val state: SquatDepthState, val uncalibratedScore: Double?, val reason: String)

object SquatDepthMath {
    /** Same linear percentile definition used by numpy, on valid raw angles. */
    fun percentile10(angles: List<Double>): Double? {
        if (angles.isEmpty() || angles.any { !it.isFinite() || it !in 0.0..180.0 }) return null
        val sorted = angles.sorted()
        val position = (sorted.size - 1) * .1
        val lower = floor(position).toInt()
        val upper = ceil(position).toInt()
        return sorted[lower] + (sorted[upper] - sorted[lower]) * (position - lower)
    }

    fun logit(feature: Double, model: SquatDepthParameters): Double? {
        if (!feature.isFinite() || feature !in 0.0..180.0) return null
        return ((feature-model.mean)/model.scale*model.coefficient+model.intercept).takeIf { it.isFinite() }
    }

    fun assess(feature: Double?, eligible: Boolean, model: SquatDepthParameters): SquatDepthScore {
        if (!eligible) return SquatDepthScore(SquatDepthState.UNKNOWN, null, "measurement_quality_uncertain")
        val value = feature?.let { logit(it, model) }
            ?: return SquatDepthScore(SquatDepthState.UNKNOWN, null, "invalid_depth_feature")
        val score = if (value >= 0) 1/(1+exp(-value)) else exp(value)/(1+exp(value))
        val state = when {
            score >= model.scoreMargin -> SquatDepthState.SHALLOW
            score <= 1-model.scoreMargin -> SquatDepthState.REFERENCE_DEPTH
            else -> SquatDepthState.UNKNOWN
        }
        return SquatDepthScore(state, score, if (state == SquatDepthState.UNKNOWN) "model_margin_uncertain" else "learned_depth_category")
    }
}
