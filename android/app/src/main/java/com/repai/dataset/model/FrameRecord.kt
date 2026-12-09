package com.repai.dataset.model

data class FrameRecord(
    val frame_id: Int,
    val timestamp: Long,
    val features: FrameFeatures
)
