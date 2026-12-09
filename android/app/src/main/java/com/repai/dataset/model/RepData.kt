package com.repai.dataset.model

data class RepData(
    val rep_id: Int,
    val frame_count: Int,
    val frames: List<FrameRecord>
)
