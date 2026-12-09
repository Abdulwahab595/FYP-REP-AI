package com.repai.dataset.model

/**
 * Structured data for a single processed frame.
 * Aligned with TECHNICAL_IMPLEMENTATION_MANUAL.md section ## 4. CORE DATA MODELS
 */
data class FrameData(
    val frameId: Int,
    val timestamp: Long,
    val kneeAngle: Double,
    val hipAngle: Double,
    val elbowAngle: Double,
    val rightElbowAngle: Double,
    val backAngle: Double,
    val leftShoulderAngle: Double,
    val rightShoulderAngle: Double,
    val phase: String,
    val velocity: Double
)
