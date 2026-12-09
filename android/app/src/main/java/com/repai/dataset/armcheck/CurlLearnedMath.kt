package com.repai.dataset.armcheck

import kotlin.math.floor

enum class CurlLearnedIssue(val key: String) {
    INCOMPLETE_EXTENSION("incomplete_extension"),
    UPPER_ARM_MOVEMENT("upper_arm_movement")
}

/**
 * Pure learned-model arithmetic only; not connected to capture or speech.
 * Input is a completed, already smoothed/resampled NORMALIZED-angle sequence.
 * Callers must handle side, tracking, view, return and preprocessing eligibility.
 * Null is unassessed; a negative score never certifies overall correct form.
 */
object CurlLearnedMath {
    fun feature(values: DoubleArray, issue: CurlLearnedIssue): Double? {
        if (values.size < 4 || values.any { !it.isFinite() || it !in 0.0..180.0 }) return null
        if (issue == CurlLearnedIssue.UPPER_ARM_MOVEMENT) {
            return percentile(values, .9) - percentile(values, .1)
        }
        // NumPy argmin chooses the first minimum when equal values occur.
        var minimumIndex = 0
        for (i in 1 until values.size) if (values[i] < values[minimumIndex]) minimumIndex = i
        val returned = values.copyOfRange(minimumIndex + 1, values.size)
        if (returned.size < 3) return null
        return percentile(returned, .9)
    }

    private fun percentile(values: DoubleArray, fraction: Double): Double {
        val sorted = values.sortedArray()
        val position = (sorted.size - 1) * fraction
        val lower = floor(position).toInt()
        val upper = (lower + 1).coerceAtMost(sorted.lastIndex)
        return sorted[lower] + (sorted[upper] - sorted[lower]) * (position - lower)
    }
}

/** Parameters exported from the fixed Iteration 2 fit, not hand-set cutoffs. */
data class CurlLearnedParameters(
    val issue: CurlLearnedIssue,
    val mean: Double,
    val scale: Double,
    val coefficient: Double,
    val intercept: Double
) {
    init {
        require(listOf(mean, scale, coefficient, intercept).all { it.isFinite() })
        require(scale > 0.0)
        require(if (issue == CurlLearnedIssue.INCOMPLETE_EXTENSION) coefficient < 0.0 else coefficient > 0.0)
    }

    /** Uncalibrated linear score; greater than zero is the fitted positive side. */
    fun logit(feature: Double?): Double? {
        if (feature == null || !feature.isFinite() || feature !in 0.0..180.0) return null
        return ((feature - mean) / scale * coefficient + intercept).takeIf { it.isFinite() }
    }
}
