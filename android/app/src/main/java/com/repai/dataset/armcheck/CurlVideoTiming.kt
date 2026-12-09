package com.repai.dataset.armcheck

/** MP4 timestamps start at zero at the first encoded pose observation. */
data class CurlVideoInfo(
    val fileName: String,
    val startModelTimestampMs: Long,
    val lastModelTimestampMs: Long,
    val width: Int,
    val height: Int,
    val frameCount: Int,
    val method: String = "upright_pose_frames_avc_v1"
) {
    fun positionMs(modelTimestampMs: Long): Long? =
        if (modelTimestampMs in startModelTimestampMs..lastModelTimestampMs)
            modelTimestampMs - startModelTimestampMs else null
}

data class CurlVideoFailure(
    val stage: String,
    val encoder: String?,
    val width: Int,
    val height: Int,
    val submittedFrames: Int,
    val writtenFrames: Int,
    val exceptionType: String,
    val message: String?,
    val codecDiagnostic: String?,
    val stack: List<String>,
    val inputPlanes: List<Map<String, Int>>
)

/** Limited-range BT.601 conversion for the encoder's YUV420 image planes. */
internal object CurlVideoPixels {
    fun y(red: Int, green: Int, blue: Int): Byte =
        (((66 * red + 129 * green + 25 * blue + 128) shr 8) + 16).coerceIn(0, 255).toByte()

    fun u(red: Int, green: Int, blue: Int): Byte =
        (((-38 * red - 74 * green + 112 * blue + 128) shr 8) + 128).coerceIn(0, 255).toByte()

    fun v(red: Int, green: Int, blue: Int): Byte =
        (((112 * red - 94 * green - 18 * blue + 128) shr 8) + 128).coerceIn(0, 255).toByte()
}
