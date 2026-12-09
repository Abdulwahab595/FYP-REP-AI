package com.repai.dataset.model

data class SessionData(
    val session_id: String,
    val user_id: String,
    val exercise: String,
    val label: String,
    val fps: Int,
    val reps: List<RepData>
)
