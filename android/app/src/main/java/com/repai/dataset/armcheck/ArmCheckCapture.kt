package com.repai.dataset.armcheck

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import java.io.File
import java.util.UUID

data class ArmCheckLive(
    val recording: Boolean, val side: ActiveArm?, val count: Int, val angles: ArmAngles, val issue: String?,
    val otherArmVisible: Boolean = false, val armed: Boolean = false, val elapsedMs: Long = 0,
    val sessionId: String? = null, val latestAssessment: CurlFormResult? = null,
    val assessmentAtElapsedMs: Long = 0, val finishState: CurlFinishState = CurlFinishState.NO_PENDING_RETURN,
    val formCoachingUnavailable: Boolean = false
)
data class ArmCheckSaved(val file: File, val record: CurlCoachRecord)

/** All methods run on the single CameraX analysis executor, including controls.
 * VIDEO mode is synchronous on that background executor: no stale async pose
 * callback can be attached to a later recording. The phone preview remains live.
 */
class ArmCheckCapture(
    private val context: Context,
    private val onReady: () -> Unit,
    private val onLive: (ArmCheckLive) -> Unit,
    private val onSaved: (ArmCheckSaved) -> Unit,
    private val onFailure: (String, Boolean) -> Unit
) {
    private var landmarker: PoseLandmarker? = null
    private var session: CurlCoachSession? = null
    private var pendingSave: CurlCoachRecord? = null
    private var setVideo: CurlSetVideo? = null
    private var latestAssessment: CurlFormResult? = null
    private var assessmentAtElapsedMs = 0L
    private var previewSide: ActiveArm? = null
    private var lastAcceptedAt = Long.MIN_VALUE
    private var lastModelTimestamp = -1L
    private var startedAtElapsed = 0L
    private var closed = false
    private var initializingFailed = false
    private var learnedModels: CurlLearnedModels? = null
    private var learnedModelLoadIssue: String? = null

    fun initialize() {
        if (closed || landmarker != null || initializingFailed) return
        try {
            landmarker = PoseLandmarker.createFromOptions(context,
                PoseLandmarker.PoseLandmarkerOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose_landmarker_lite.task").build())
                    .setRunningMode(RunningMode.VIDEO)
                    .setNumPoses(1)
                    .build())
            // Counting remains available on asset failure; agreement coaching abstains.
            try {
                learnedModels = context.assets.open(CurlLearnedModels.ASSET_NAME).use { CurlLearnedModels.parse(it.readBytes()) }
                learnedModelLoadIssue = null
            } catch (_: Exception) {
                learnedModels = null
                learnedModelLoadIssue = "learned_asset_validation_failed"
            }
            onReady()
        } catch (error: Exception) {
            initializingFailed = true
            onFailure("Could not start body tracking: ${error.message}", false)
        }
    }

    fun selectPreviewArm(side: ActiveArm) {
        if (session == null) previewSide = side
    }

    fun start(side: ActiveArm, setup: CurlCoachSetup) {
        if (closed || landmarker == null) {
            onFailure("Camera tracking is not ready. Reopen the app if this persists.", false)
            return
        }
        if (session != null || pendingSave != null) {
            onFailure("Finish or retry saving the current check first.", pendingSave != null)
            return
        }
        val now = System.currentTimeMillis()
        previewSide = side
        latestAssessment = null
        assessmentAtElapsedMs = 0
        session = CurlCoachSession(side, "coach_${side.wireName}_${now}_${UUID.randomUUID()}", now,
            mapOf("manufacturer" to Build.MANUFACTURER, "model" to Build.MODEL,
                "android_sdk" to Build.VERSION.SDK_INT.toString(), "app_version" to "0.16-reference-depth-coach",
                "camera" to "rear", "orientation" to "portrait",
                "pose_running_mode" to "VIDEO_on_camera_worker",
                "landmark_coordinate_space" to "normalized_upright_rotated_bitmap",
                "counting_geometry" to "upright_pixel_scaled_angles"), setup,
            learnedModels = learnedModels, learnedModelLoadIssue = learnedModelLoadIssue,
            coachingMode = CurlCoachingMode.MODEL_RULE_AGREEMENT)
        startedAtElapsed = SystemClock.elapsedRealtime()
        setVideo = CurlSetVideo(File(context.filesDir, "arm_checks"), checkNotNull(session).id)
    }

    fun process(imageProxy: ImageProxy) {
        val pose = landmarker ?: return
        if (closed) return
        val arrival = SystemClock.elapsedRealtime()
        if (lastAcceptedAt != Long.MIN_VALUE && arrival - lastAcceptedAt < 83) return
        lastAcceptedAt = arrival
        if (session != null && arrival - startedAtElapsed >= 180_000) {
            finish("time_limit")
            return
        }
        var original: Bitmap? = null
        var upright: Bitmap? = null
        try {
            val rotation = imageProxy.imageInfo.rotationDegrees
            val sourceTimeNs = imageProxy.imageInfo.timestamp
            original = imageProxy.toBitmap()
            upright = if (rotation == 0) original else Bitmap.createBitmap(original, 0, 0,
                original.width, original.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
            val geometry = FrameGeometry(imageProxy.width, imageProxy.height, rotation, upright.width, upright.height)
            val modelTime = (sourceTimeNs / 1_000_000).coerceAtLeast(lastModelTimestamp + 1)
            lastModelTimestamp = modelTime
            val input = BitmapImageBuilder(upright).build()
            val result = try {
                val detected = pose.detectForVideo(input, modelTime)
                // Closing MPImage recycles its bitmap. Both consumers finish first.
                if (session != null) setVideo?.append(upright, modelTime)
                detected
            } finally {
                input.close()
            }
            fun Float.finiteOrNull(): Double? = toDouble().takeIf { it.isFinite() }
            val points = result.landmarks().firstOrNull()?.mapIndexed { index, point ->
                LandmarkSample(index, point.x().finiteOrNull(), point.y().finiteOrNull(), point.z().finiteOrNull(),
                    point.visibility().orElse(null)?.finiteOrNull(), point.presence().orElse(null)?.finiteOrNull())
            } ?: emptyList()
            val normalized = ArmGeometry.angles(points)
            val scaled = ArmGeometry.angles(points, geometry.processedWidth.toDouble(), geometry.processedHeight.toDouble())
            val observation = ArmObservation(modelTime, sourceTimeNs, arrival, geometry, points, normalized, scaled)
            val current = session
            val step = current?.append(observation)
            step?.finalized?.lastOrNull()?.let {
                latestAssessment = it.assessment
                assessmentAtElapsedMs = arrival - startedAtElapsed
            }
            val side = current?.side ?: previewSide
            val quality = step?.qualityIssue ?: side?.let { ArmGeometry.qualityIssue(points, it) }
            val otherSide = if (side == ActiveArm.LEFT) ActiveArm.RIGHT else ActiveArm.LEFT
            onLive(ArmCheckLive(current != null, side, current?.repCount ?: 0, scaled, quality,
                side != null && ArmGeometry.qualityIssue(points, otherSide) == null,
                current?.isArmed ?: false, if (current != null) arrival - startedAtElapsed else 0,
                current?.id, if (current != null) latestAssessment else null, assessmentAtElapsedMs,
                current?.finishState(SystemClock.elapsedRealtime()) ?: CurlFinishState.NO_PENDING_RETURN,
                current != null && current.setup == CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW && learnedModels == null))
            // Eight is a target. Never truncate the final lowering to auto-save.
            if (current != null && current.frameCount >= 2200) {
                finish("frame_limit")
            }
        } catch (error: Exception) {
            if (session != null) finish("processing_error")
            onFailure("Tracking stopped: ${error.message}", pendingSave != null)
        } finally {
            if (upright !== original && upright?.isRecycled == false) upright.recycle()
            if (original?.isRecycled == false) original.recycle()
        }
    }

    fun logSpeechAttempt(attempt: CurlSpeechAttempt) { session?.appendSpeechAttempt(attempt) }

    fun finish(reason: String) {
        session?.let {
            val finished = it.finish(reason, SystemClock.elapsedRealtime())
            val video = setVideo?.finish()
            pendingSave = finished.copy(video = video, videoIssue = setVideo?.issue,
                videoFailure = setVideo?.failure)
            setVideo = null
            session = null
        }
        val record = pendingSave ?: return
        try {
            val directory = File(context.filesDir, "arm_checks")
            check(directory.isDirectory || directory.mkdirs()) { "Cannot create recording folder." }
            val file = File(directory, "${record.sessionId}.json")
            if (!file.exists()) {
                val temporary = File(directory, "${record.sessionId}.pending")
                temporary.writeText(CurlCoachJson.encode(record), Charsets.UTF_8)
                check(temporary.renameTo(file)) { "Cannot finish saving recording." }
            }
            pendingSave = null
            onSaved(ArmCheckSaved(file, record))
        } catch (error: Exception) {
            onFailure("Recording has not been saved. Tap Retry save. ${error.message}", true)
        }
    }

    fun close() {
        if (closed) return
        finish("app_closed")
        closed = true
        landmarker?.close()
        landmarker = null
    }
}
