package com.repai.dataset.armcheck

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import java.io.File
import java.util.UUID

/** Pose creation, inference, fallback and close all use the same analysis worker. */
internal class SquatCoachCapture(private val context: Context,
    private val onReady: () -> Unit, private val onLive: (SquatCoachLive) -> Unit,
    private val onSaved: (SquatCoachRecord) -> Unit, private val onFailure: (String,Boolean,Boolean) -> Unit,
    private val referenceFree: Boolean=false) {
    private var pose: PoseLandmarker? = null
    private var delegate = Delegate.CPU
    private var delegateFallback: String? = null
    private var model: SquatModelBundle? = null
    private var referenceModel: SquatReferenceModel? = null
    private var modelIssue: String? = null
    private var side: SquatSide? = null
    private var session: SquatReferenceSession? = null
    private val readiness=SquatTrackingReadiness()
    private var video: AsyncSquatVideo? = null
    private var pending: SquatCoachRecord? = null
    private var closed = false
    private var lastAccepted = -1L
    private var lastModelTime = -1L
    private var startElapsed = 0L
    private var latestReceived = 0L

    private fun create(selected: Delegate): PoseLandmarker = PoseLandmarker.createFromOptions(context,
        PoseLandmarker.PoseLandmarkerOptions.builder().setBaseOptions(BaseOptions.builder()
            .setModelAssetPath("pose_landmarker_lite.task").setDelegate(selected).build())
            .setRunningMode(RunningMode.VIDEO).setNumPoses(1).build())

    fun initialize() {
        if (closed || pose != null) return
        try {
            try { delegate=Delegate.GPU; pose=create(delegate) }
            catch (error: Exception) {
                delegateFallback="gpu_initialization: ${error.javaClass.simpleName}"
                delegate=Delegate.CPU; pose=create(delegate)
            }
            if(!referenceFree) {
                try { model=context.assets.open(SquatModelBundle.ASSET).use { SquatModelBundle.parse(it.readBytes()) } }
                catch (_: Exception) { modelIssue="squat_model_bundle_validation_failed" }
                try { referenceModel=context.assets.open(SquatReferenceModel.ASSET).use { SquatReferenceModel.parse(it.readBytes()) } }
                catch (_: Exception) { modelIssue=listOfNotNull(modelIssue,"reference_model_bundle_validation_failed").joinToString(";") }
            }
            onReady()
        } catch (error: Exception) { onFailure("Body tracking could not start: ${error.message}", false, false) }
    }

    fun selectSide(selected: SquatSide) { if (session == null) { side=selected;readiness.reset() } }

    fun start(selected: SquatSide, viewConfirmed: Boolean) {
        if (closed || pose == null || session != null || pending != null) {
            onFailure("Finish or save the current set before starting another.",pending != null,pose!=null && !closed); return
        }
        side=selected
        val now=System.currentTimeMillis()
        val id="squat_${selected.wireName}_${now}_${UUID.randomUUID()}"
        val version=context.packageManager.getPackageInfo(context.packageName,0).versionName.orEmpty()
        session=SquatReferenceSession(id,selected,now,mapOf("manufacturer" to Build.MANUFACTURER,
            "model" to Build.MODEL,"android_sdk" to Build.VERSION.SDK_INT.toString(),"app_version" to version,
            "camera" to "rear","orientation" to "portrait","initial_delegate" to delegate.name,
            "pose_model" to "pose_landmarker_lite.task","target_sample_interval_ms" to "125",
            "video_target_interval_ms" to "250","mode" to "phone_validation_preview",
            "depth_protocol" to if(referenceFree) "direct_side_view_thigh_geometry" else "two_reference_setup_reps_then_working_set"),
            viewConfirmed,model,referenceModel,modelIssue,referenceFree,validateStandingMotion=referenceFree)
        readiness.reset()
        video=AsyncSquatVideo(File(context.filesDir,"squat_checks"),id)
        startElapsed=SystemClock.elapsedRealtime();latestReceived=0
    }

    fun noteSpeech(attempt: SquatSpeechAttempt) { session?.noteSpeech(attempt) }

    fun process(proxy: ImageProxy) {
        if (closed || pose == null) return
        val received=SystemClock.elapsedRealtime()
        if (lastAccepted >= 0 && received-lastAccepted < 125) return
        lastAccepted=received
        if (session != null && received-startElapsed >= 180_000) { finish("time_limit"); return }
        var original: Bitmap?=null
        var upright: Bitmap?=null
        try {
            val rotation=proxy.imageInfo.rotationDegrees
            val sourceNs=proxy.imageInfo.timestamp
            original=proxy.toBitmap()
            upright=if (rotation==0) original else Bitmap.createBitmap(original,0,0,original.width,original.height,
                Matrix().apply { postRotate(rotation.toFloat()) },true)
            val geometry=FrameGeometry(proxy.width,proxy.height,rotation,upright.width,upright.height)
            val converted=SystemClock.elapsedRealtime()
            var inferenceFinished=converted
            val time=(sourceNs/1_000_000).coerceAtLeast(lastModelTime+1);lastModelTime=time
            val input=BitmapImageBuilder(upright).build()
            val result=try {
                val detected=try { checkNotNull(pose).detectForVideo(input,time) }
                catch (error: RuntimeException) {
                    if (delegate != Delegate.GPU) throw error
                    pose?.close();delegate=Delegate.CPU
                    delegateFallback="gpu_inference: ${error.javaClass.simpleName}"
                    pose=create(delegate)
                    checkNotNull(pose).detectForVideo(input,time)
                }
                inferenceFinished=SystemClock.elapsedRealtime()
                video?.offer(upright,time)
                detected
            } finally { input.close() }
            fun Float.finite(): Double? = toDouble().takeIf { it.isFinite() }
            val points=result.landmarks().firstOrNull()?.mapIndexed { index,p ->
                LandmarkSample(index,p.x().finite(),p.y().finite(),p.z().finite(),
                    p.visibility().orElse(null)?.finite(),p.presence().orElse(null)?.finite())
            } ?: emptyList()
            val observation=SquatObservation(time,sourceNs,received,geometry,points,
                converted-received,inferenceFinished-converted,delegate.name)
            val current=session
            val before=current?.count ?: 0
            current?.append(observation)
            if ((current?.count ?: 0)>before) latestReceived=received
            val leg=side?.let { SquatGeometry.measure(observation,it) }
            val legReady=leg?.let { readiness.advance(time,it) } ?: false
            val issue=current?.issue ?: leg?.issue
            onLive(SquatCoachLive(current!=null,current?.count ?: 0,current?.armed ?: false,current?.active ?: false,
                issue,current?.latest,latestReceived,if (current!=null) received-startElapsed else 0,
                referenceFree || (model!=null && referenceModel!=null),current?.id,current?.liveReference(),leg?.confidence ?: 0.0,legReady,side))
            if (current!=null && current.frameCount>=1800) finish("frame_limit")
        } catch (error: Exception) {
            if (session!=null) finish("processing_error")
            runCatching { pose?.close() };pose=null
            onFailure("Tracking stopped. Reopen the app to restart. ${error.message}",pending!=null,false)
        } finally {
            if (upright!==original && upright?.isRecycled==false) upright.recycle()
            if (original?.isRecycled==false) original.recycle()
        }
    }

    fun finish(reason: String) {
        session?.let { current ->
            val result=video?.finish()
            val record=current.finish(reason)
            pending=record.copy(video=result?.info,videoIssue=result?.issue,
                videoFailure=result?.failure,videoFramesDropped=result?.dropped ?: 0,
                device=record.device + mapOf("final_delegate" to delegate.name,
                    "delegate_fallback" to (delegateFallback ?: "none")))
            session=null;video=null
        }
        val record=pending ?: return
        try {
            val dir=File(context.filesDir,"squat_checks")
            check(dir.isDirectory || dir.mkdirs())
            val file=File(dir,record.sessionId+".json")
            if (!file.exists()) {
                val temporary=File(dir,record.sessionId+".pending")
                temporary.writeText(SquatCoachJson.encode(record),Charsets.UTF_8)
                check(temporary.renameTo(file))
            }
            pending=null;onSaved(record)
        } catch (error: Exception) { onFailure("Set not saved. Tap Retry save. ${error.message}",true,pose!=null && !closed) }
    }

    fun close() {
        if (closed) return
        if (session!=null) finish("app_closed")
        closed=true;pose?.close();pose=null
    }
}
