package com.repai.dataset.armcheck

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.repai.dataset.rep.ShoulderPressMotionEvent
import com.repai.dataset.rep.ShoulderPressMotionStatus

data class ShoulderCoachRep(val number: Int, val motion: ShoulderPressMotionEvent,
    val input: ShoulderExtensionInput, val result: ShoulderExtensionScore)
data class ShoulderSpeechAttempt(val sessionId: String, val kind: String, val text: String,
    val repNumber: Int?, val elapsedRealtimeMs: Long, val outcome: String)
data class ShoulderCoachRecord(
    val schemaVersion: String="shoulder-coach-v1", val exercise: String="shoulder_press",
    val sessionId: String, val startedAtEpochMs: Long, val device: Map<String,String>,
    val frontViewConfirmed: Boolean, val viewVerification: String="user_declaration_only",
    val targetReps: Int=8, val model: ShoulderExtensionModelInfo?, val modelLoadIssue: String?,
    val endReason: String, val detectedReps: Int, val observations: List<ShoulderPressMotionEvent>,
    val reps: List<ShoulderCoachRep>, val frames: List<ArmObservation>,
    val speechAttempts: List<ShoulderSpeechAttempt>, val assessmentClosedAtMs: Long?,
    val video: CurlVideoInfo?=null, val videoIssue: String?=null,
    val videoFailure: CurlVideoFailure?=null, val videoFramesDropped: Int=0)

class ShoulderCoachSession(val id: String, private val epoch: Long, private val device: Map<String,String>,
    private val viewConfirmed: Boolean, private val model: ShoulderExtensionModel?,
    private val modelIssue: String?, private val target: Int=8) {
    init { require(target in 1..100) }
    private val counter=ShoulderPressCounter()
    private val frames=mutableListOf<ArmObservation>()
    private val events=mutableListOf<ShoulderPressMotionEvent>()
    private val reps=mutableListOf<ShoulderCoachRep>()
    private val speech=mutableListOf<ShoulderSpeechAttempt>()
    private var closedAt: Long?=null
    private var finished: ShoulderCoachRecord?=null
    val count get()=reps.size
    val frameCount get()=frames.size
    val active get()=closedAt==null && counter.active
    val armed get()=closedAt==null && counter.armed
    val issue get()=counter.issue
    val latest get()=reps.lastOrNull()
    fun append(input: ArmObservation) {
        check(finished==null && frames.size<1800)
        val frame=input.copy(landmarks=input.landmarks.toList())
        frames+=frame
        if(closedAt!=null) return
        counter.advance(frame)?.let { event ->
            events+=event
            if(event.status!=ShoulderPressMotionStatus.COMPLETED) return@let
            val feature=ShoulderExtensionInputAdapter.extract(frames,event)
            val result=when {
                !viewConfirmed -> ShoulderExtensionScore(ShoulderExtensionState.UNKNOWN,null,"front_view_not_confirmed")
                model==null -> ShoulderExtensionScore(ShoulderExtensionState.UNKNOWN,null,"model_unavailable")
                else -> ShoulderExtensionMath.assess(feature.feature,feature.eligible,model.parameters)
            }
            reps+=ShoulderCoachRep(reps.size+1,event,feature,result)
            check(reps.size==counter.count)
            if(count>=target) { closedAt=event.confirmedAtMs;counter.finish()?.let(events::add) }
        }
    }
    fun noteSpeech(attempt: ShoulderSpeechAttempt) { if(finished==null && attempt.sessionId==id) speech+=attempt }
    fun finish(reason: String): ShoulderCoachRecord {
        finished?.let { return it }
        counter.finish()?.let(events::add)
        return ShoulderCoachRecord(sessionId=id,startedAtEpochMs=epoch,device=device.toMap(),
            frontViewConfirmed=viewConfirmed,targetReps=target,model=model?.info,modelLoadIssue=modelIssue,
            endReason=reason,detectedReps=count,observations=events.toList(),reps=reps.toList(),
            frames=frames.toList(),speechAttempts=speech.toList(),assessmentClosedAtMs=closedAt).also { finished=it }
    }
}

object ShoulderCoachJson {
    private val gson=GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).serializeNulls().create()
    fun encode(record: ShoulderCoachRecord): String=gson.toJson(record)
    fun decode(json: String): ShoulderCoachRecord=gson.fromJson(json,ShoulderCoachRecord::class.java).also {
        require(it.schemaVersion=="shoulder-coach-v1" && it.exercise=="shoulder_press")
        require(it.sessionId.matches(Regex("press_[0-9]+_[a-zA-Z0-9-]+")))
        require(it.frames.size<=1800 && it.targetReps in 1..100 && it.detectedReps in 0..it.targetReps)
        require(it.detectedReps==it.reps.size)
        require(it.reps.withIndex().all { (index,rep) -> rep.number==index+1 &&
            rep.motion.status==ShoulderPressMotionStatus.COMPLETED && rep.result.reason.isNotBlank() })
        require(it.observations.count { e -> e.status==ShoulderPressMotionStatus.COMPLETED }==it.detectedReps)
    }
}

data class ShoulderCoachLive(val recording: Boolean, val count: Int, val armed: Boolean, val active: Boolean,
    val issue: String?, val latest: ShoulderCoachRep?, val latestReceivedAtMs: Long,
    val elapsedMs: Long, val modelAvailable: Boolean, val sessionId: String?, val trackingReady: Boolean)
data class ShoulderVoiceCue(val kind: String, val text: String, val repNumber: Int?)

class ShoulderSpeechPolicy {
    private var latestRep=0
    private var lastCorrectionAt: Long?=null
    private var targetAnnounced=false
    fun next(live: ShoulderCoachLive, now: Long): ShoulderVoiceCue? {
        if(!live.recording || live.latest==null || live.count<=latestRep) return null
        latestRep=live.count
        // Mark even stale events as consumed: they must not speak after tracking resumes.
        if(now<live.latestReceivedAtMs || now-live.latestReceivedAtMs>2000) return null
        val correction=live.latest.result.state==ShoulderExtensionState.INCOMPLETE_EXTENSION
        if(live.count>=8 && !targetAnnounced) {
            targetAnnounced=true
            return ShoulderVoiceCue("target_reached",if(correction)
                "Eight reps reached. Press a little higher with control next time. Tap Finish."
                else "Eight reps reached. Tap Finish.",live.count)
        }
        if(correction && (lastCorrectionAt==null || now-lastCorrectionAt!!>=6000)) {
            lastCorrectionAt=now
            return ShoulderVoiceCue("incomplete_overhead_extension","Press a little higher with control.",live.count)
        }
        return null
    }
}

object ShoulderCoachPresentation {
    fun repLine(rep: ShoulderCoachRep)= "Rep ${rep.number} · "+when(rep.result.state) {
        ShoulderExtensionState.INCOMPLETE_EXTENSION -> "Finish the upward press with control."
        ShoulderExtensionState.REFERENCE_EXTENSION -> "No extension issue observed."
        ShoulderExtensionState.UNKNOWN -> "Arm extension could not be assessed."
    }
    fun status(live: ShoulderCoachLive): String=when {
        live.count>=8 -> "Eight reps reached · tap Finish."
        live.issue!=null || !live.trackingReady -> "Keep both arms, hands and hips visible, facing the camera."
        live.active -> "Press and return with control."
        live.armed -> "Ready · press upward from the bent-arm position."
        else -> "Hold the bent-arm starting position briefly."
    }
    fun summary(record: ShoulderCoachRecord): String {
        val bad=record.reps.count { it.result.state==ShoulderExtensionState.INCOMPLETE_EXTENSION }
        val good=record.reps.count { it.result.state==ShoulderExtensionState.REFERENCE_EXTENSION }
        val unknown=record.detectedReps-bad-good
        val byRep=if(record.reps.isEmpty()) "No complete press and return was counted."
            else record.reps.joinToString("\n",transform=::repLine)
        return "${record.detectedReps} / ${record.targetReps} reps counted\n\nArm extension\n"+
            "$bad need attention · $good no issue observed · $unknown could not be assessed\n\n"+
            byRep+"\n\n"+(if(bad>0) "For your next set: finish the upward press with control."
            else if(unknown>0) "Keep both arms clearly visible for the next set."
            else "Keep the same controlled movement.")+"\n\n"+
            "Extension check only. Unassessed reps are not labelled correct. An unfinished movement is not counted.\nSaved on this phone."
    }
}
