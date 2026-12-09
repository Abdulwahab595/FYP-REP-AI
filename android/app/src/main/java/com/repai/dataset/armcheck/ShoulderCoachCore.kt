package com.repai.dataset.armcheck

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.repai.dataset.rep.ShoulderPressMotionEvent
import com.repai.dataset.rep.ShoulderPressMotionStatus

data class ShoulderCoachRep(val number: Int, val motion: ShoulderPressMotionEvent,
    val input: ShoulderExtensionInput, val result: ShoulderExtensionScore,
    val uneven:ShoulderUnevenAssessment?=null)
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
    val videoFailure: CurlVideoFailure?=null, val videoFramesDropped: Int=0,
    val unevenModel:ShoulderUnevenModelInfo?=null,val unevenModelLoadIssue:String?=null)

class ShoulderCoachSession(val id: String, private val epoch: Long, private val device: Map<String,String>,
    private val viewConfirmed: Boolean, private val model: ShoulderExtensionModel?,
    private val modelIssue: String?, private val target: Int=8,
    private val unevenModel:ShoulderUnevenModel?=null,private val unevenModelIssue:String?=null,
    private val unevenCheckEnabled:Boolean=false) {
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
            val uneven=if(unevenCheckEnabled) {
                val input=ShoulderUnevenInputAdapter.extract(frames,event)
                val score=when {
                    !viewConfirmed -> ShoulderUnevenScore(ShoulderUnevenState.UNKNOWN,null,"front_view_not_confirmed")
                    unevenModel==null -> ShoulderUnevenScore(ShoulderUnevenState.UNKNOWN,null,"model_unavailable")
                    else -> ShoulderUnevenMath.assess(input.feature,input.eligible,unevenModel.parameters)
                }
                ShoulderUnevenAssessment(input,score)
            } else null
            reps+=ShoulderCoachRep(reps.size+1,event,feature,result,uneven)
            check(reps.size==counter.count)
            if(count>=target) { closedAt=event.confirmedAtMs;counter.finish()?.let(events::add) }
        }
    }
    fun noteSpeech(attempt: ShoulderSpeechAttempt) { if(finished==null && attempt.sessionId==id) speech+=attempt }
    fun finish(reason: String): ShoulderCoachRecord {
        finished?.let { return it }
        counter.finish()?.let(events::add)
        return ShoulderCoachRecord(schemaVersion=if(unevenCheckEnabled) "shoulder-coach-v2" else "shoulder-coach-v1",
            sessionId=id,startedAtEpochMs=epoch,device=device.toMap(),
            frontViewConfirmed=viewConfirmed,targetReps=target,model=model?.info,modelLoadIssue=modelIssue,
            endReason=reason,detectedReps=count,observations=events.toList(),reps=reps.toList(),
            frames=frames.toList(),speechAttempts=speech.toList(),assessmentClosedAtMs=closedAt,
            unevenModel=if(unevenCheckEnabled) unevenModel?.info else null,
            unevenModelLoadIssue=if(unevenCheckEnabled) unevenModelIssue else null).also { finished=it }
    }
}

object ShoulderCoachJson {
    private val gson=GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).serializeNulls().create()
    fun encode(record: ShoulderCoachRecord): String=gson.toJson(record)
    fun decode(json: String): ShoulderCoachRecord=gson.fromJson(json,ShoulderCoachRecord::class.java).also {
        require(it.schemaVersion in setOf("shoulder-coach-v1","shoulder-coach-v2") && it.exercise=="shoulder_press")
        require(it.sessionId.matches(Regex("press_[0-9]+_[a-zA-Z0-9-]+")))
        require(it.frames.size<=1800 && it.targetReps in 1..100 && it.detectedReps in 0..it.targetReps)
        require(it.detectedReps==it.reps.size)
        require(it.reps.withIndex().all { (index,rep) -> rep.number==index+1 &&
            rep.motion.status==ShoulderPressMotionStatus.COMPLETED && rep.result.reason.isNotBlank() })
        require(it.observations.count { e -> e.status==ShoulderPressMotionStatus.COMPLETED }==it.detectedReps)
        if(it.schemaVersion=="shoulder-coach-v2") require(it.reps.all { rep ->
            val result=rep.uneven?.result
            result!=null && result.state in ShoulderUnevenState.entries && result.reason.isNotBlank() &&
                (result.errorScore==null || result.errorScore.isFinite() && result.errorScore in 0.0..1.0)
        })
    }
}

data class ShoulderCoachLive(val recording: Boolean, val count: Int, val armed: Boolean, val active: Boolean,
    val issue: String?, val latest: ShoulderCoachRep?, val latestReceivedAtMs: Long,
    val elapsedMs: Long, val modelAvailable: Boolean, val sessionId: String?, val trackingReady: Boolean,
    val unevenModelAvailable:Boolean=false)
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
        val correction=ShoulderCoachPresentation.correction(live.latest)
        if(live.count>=8 && !targetAnnounced) {
            targetAnnounced=true
            return ShoulderVoiceCue("target_reached",ShoulderCoachPresentation.targetText(live.latest),live.count)
        }
        if(correction!=null && (lastCorrectionAt==null || now-lastCorrectionAt!!>=6000)) {
            lastCorrectionAt=now
            return ShoulderVoiceCue(checkNotNull(ShoulderCoachPresentation.correctionKind(live.latest)),correction,live.count)
        }
        return null
    }
}

object ShoulderCoachPresentation {
    fun correctionKind(rep:ShoulderCoachRep):String? {
        val extension=rep.result.state==ShoulderExtensionState.INCOMPLETE_EXTENSION
        val uneven=rep.uneven?.result?.state==ShoulderUnevenState.UNEVEN_PRESS
        return when {
            extension && uneven -> "incomplete_extension_and_uneven_press"
            extension -> "incomplete_overhead_extension"
            uneven -> "uneven_press"
            else -> null
        }
    }
    fun correction(rep:ShoulderCoachRep):String?=when(correctionKind(rep)) {
        "incomplete_extension_and_uneven_press" -> CoachCorrectionText.SHOULDER_BOTH
        "incomplete_overhead_extension" -> CoachCorrectionText.SHOULDER_EXTENSION
        "uneven_press" -> CoachCorrectionText.SHOULDER_UNEVEN
        else -> null
    }
    fun targetText(rep:ShoulderCoachRep):String=when(correctionKind(rep)) {
        "incomplete_extension_and_uneven_press" -> CoachCorrectionText.SHOULDER_BOTH_TARGET
        "incomplete_overhead_extension" -> CoachCorrectionText.SHOULDER_TARGET
        "uneven_press" -> CoachCorrectionText.SHOULDER_UNEVEN_TARGET
        else -> "Eight reps reached. Tap Finish."
    }
    fun repLine(rep: ShoulderCoachRep):String {
        val text=correction(rep) ?: when {
            rep.uneven==null -> if(rep.result.state==ShoulderExtensionState.UNKNOWN)
                "Arm extension could not be assessed." else "No extension issue observed."
            rep.result.state==ShoulderExtensionState.UNKNOWN && rep.uneven.result.state==ShoulderUnevenState.UNKNOWN ->
                "Both form checks could not be assessed."
            rep.result.state==ShoulderExtensionState.UNKNOWN -> "Arm extension could not be assessed."
            rep.uneven.result.state==ShoulderUnevenState.UNKNOWN -> "Uneven press could not be assessed."
            else -> "No issue observed in these two checks."
        }
        return "Rep ${rep.number} · $text"
    }
    fun status(live: ShoulderCoachLive): String=when {
        live.count>=8 -> "Eight reps reached · tap Finish."
        live.issue!=null || !live.trackingReady -> "Keep both arms, hands and hips visible, facing the camera."
        live.active -> "Press and return with control."
        live.armed -> "Ready · press upward from the bent-arm position."
        else -> "Hold the bent-arm starting position briefly."
    }
    fun summary(record: ShoulderCoachRecord): String {
        val saved=CoachSetSummary.from(record)
        val byRep=if(record.reps.isEmpty()) "No complete press and return was counted."
            else record.reps.joinToString("\n",transform=::repLine)
        return "${record.detectedReps} / ${record.targetReps} reps counted\n\n"+
            saved.checks.joinToString("\n\n") { "${it.title}\n${it.result}\n${it.coverage}" }+
            "\n\n"+byRep+"\n\nFor your next set: ${saved.nextSet}\n\n"+
            saved.notes.joinToString("\n")+"\nSaved on this phone."
    }
}
