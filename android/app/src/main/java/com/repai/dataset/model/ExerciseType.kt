package com.repai.dataset.model

/**
 * Defines the types of exercises supported by the system and their valid labels.
 */
enum class ExerciseType(val validLabels: List<String>) {
    SQUAT(
        listOf("correct", "back_bent", "knee_forward", "shallow", "asymmetry")
    ),
    BICEP_CURL(
        listOf("correct", "elbow_moving", "partial_range", "fast_swing")
    ),
    SHOULDER_PRESS(
        listOf("correct", "back_arch", "incomplete_extension", "uneven_press")
    )
}
