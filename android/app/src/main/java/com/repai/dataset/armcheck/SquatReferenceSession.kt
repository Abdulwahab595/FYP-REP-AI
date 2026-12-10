package com.repai.dataset.armcheck

import kotlin.math.abs

enum class SquatReferenceStatus { COLLECTING, READY, LOST, UNAVAILABLE }

data class SquatReferenceAttempt(val number: Int, val motion: CurlCycleObservation,
    val input: SquatDepthInput, val bottom: SquatThighInput,
    val kneeGate: SquatDepthScore?, val thighGate: SquatDepthScore?,
    val acceptedAsCandidate: Boolean, val reason: String)

data class SquatReferenceSnapshot(val status: SquatReferenceStatus,
    val supportAttemptNumbers: List<Int>, val targetThighFeature: Double?,
    val establishedAtMs: Long?, val invalidatedAtMs: Long?, val reason: String?,
    val referenceValidation: String="user_declared_complete; tracking/model consistency only, not technique certification",
    val scope: String="same person, side and fixed camera; never reused for a new set")

data class SquatReferenceDecision(val bottom: SquatThighInput,
    val referenceThighFeature: Double?, val relativeFeature: Double?,
    val supportAttemptNumbers: List<Int>, val referenceEstablishedAtMs: Long?)

data class SquatReferenceLive(val snapshot: SquatReferenceSnapshot, val attempts: Int,
    val latestAttempt: SquatReferenceAttempt?, val eventReceivedAtMs: Long)

/** Legacy reference setup and the direct depth preview share the same cycle observer. */
class SquatReferenceSession(val id: String, val side: SquatSide, private val epochMs: Long,
    private val device: Map<String,String>, private val viewConfirmed: Boolean,
    private val kneeModel: SquatModelBundle?, private val referenceModel: SquatReferenceModel?,
    private val modelIssue: String?, val referenceFree: Boolean=false,
    private val validateStandingMotion: Boolean=false) {
    init { require(!validateStandingMotion || referenceFree) }
    private val observer=CurlCycleObserver(SquatCoachSettings.observer)
    private val frames=mutableListOf<SquatObservation>()
    private val events=mutableListOf<CurlCycleObservation>()
    private val attempts=mutableListOf<SquatReferenceAttempt>()
    private val support=mutableListOf<SquatReferenceAttempt>()
    private val reps=mutableListOf<SquatCoachRep>()
    private val speech=mutableListOf<SquatSpeechAttempt>()
    private var target: Double?=null
    private var establishedAt: Long?=null
    private var invalidatedAt: Long?=null
    private var contextIssue: String?=null
    private var referenceEventReceived=0L
    private var lastUsableTime: Long?=null
    private var previousGeometry: Pair<Int,Int>?=null
    private var finished: SquatCoachRecord?=null
    private var assessmentClosedAt: Long?=null
    val count get()=reps.size
    val frameCount get()=frames.size
    val armed get()=observer.isArmed
    val active get()=observer.isActive
    val issue get()=observer.lastInputIssue
    val latest get()=reps.lastOrNull()
    val modelAvailable get()=referenceFree || (kneeModel!=null && referenceModel!=null)
    val referenceStatus get()=when {
        referenceFree -> if(viewConfirmed) SquatReferenceStatus.READY else SquatReferenceStatus.UNAVAILABLE
        !modelAvailable || !viewConfirmed -> SquatReferenceStatus.UNAVAILABLE
        invalidatedAt!=null -> SquatReferenceStatus.LOST
        target!=null -> SquatReferenceStatus.READY
        else -> SquatReferenceStatus.COLLECTING
    }
    fun snapshot()=SquatReferenceSnapshot(referenceStatus,support.map { it.number },target,
        establishedAt,invalidatedAt,contextIssue ?: when {
            !viewConfirmed -> "side_view_not_confirmed"
            !modelAvailable -> "reference_model_unavailable"
            else -> null
        })
    fun liveReference()=if(referenceFree) null else SquatReferenceLive(snapshot(),attempts.size,attempts.lastOrNull(),referenceEventReceived)

    private fun contextChanged(time: Long, received: Long, reason: String) {
        if(target!=null && invalidatedAt==null) {
            invalidatedAt=time;contextIssue=reason;referenceEventReceived=received
        } else if(target==null && support.isNotEmpty()) {
            support.clear();contextIssue="tracking_changed_repeat_reference";referenceEventReceived=received
        }
    }

    fun append(input: SquatObservation) {
        check(finished==null && frames.size<1800)
        val frame=input.copy(landmarks=input.landmarks.toList())
        val previousTime=frames.lastOrNull()?.timestampMs
        frames+=frame
        // After eight confirmed working reps, phone handling cannot add reps or
        // retroactively lose the target. Raw capture continues until Finish.
        if(assessmentClosedAt!=null) return
        val leg=SquatGeometry.measure(frame,side)
        val geometry=frame.geometry.processedWidth to frame.geometry.processedHeight
        val changed=previousGeometry!=null && previousGeometry!=geometry
        val increasing=previousTime==null || frame.timestampMs>previousTime
        if(increasing) {
            if(changed) contextChanged(frame.timestampMs,frame.receivedElapsedRealtimeMs,"camera_geometry_changed")
            val timeout=referenceModel?.trackingLossTimeoutMs ?: 2000L
            if(lastUsableTime?.let { frame.timestampMs-it>timeout }==true)
                contextChanged(frame.timestampMs,frame.receivedElapsedRealtimeMs,"tracking_lost_reset_depth")
            if(leg.issue==null) lastUsableTime=frame.timestampMs
            previousGeometry=geometry
        }
        val inputIssue=if(changed) "geometry_changed" else leg.issue
        observer.advance(frame.timestampMs,leg.kneeDegrees,inputIssue)?.let { observed ->
            val quality=if(observed.status==CurlCycleObservationStatus.COMPLETED)
                SquatDepthInputAdapter.extract(frames,observed,side) else null
            val motionEvidence=if(validateStandingMotion && quality!=null)
                SquatMotionGuard.evaluate(frames,observed,side,quality) else null
            val event=if(motionEvidence?.reject==true) observed.copy(
                status=CurlCycleObservationStatus.INCOMPLETE,reason=SquatMotionGuard.REJECTION_REASON) else observed
            events+=event
            if(event.status!=CurlCycleObservationStatus.COMPLETED) return@let
            val input=checkNotNull(quality)
            val bottom=SquatBottomGeometry.extract(frames,event,side,input)
            if(!referenceFree && referenceStatus==SquatReferenceStatus.COLLECTING) {
                collectReference(event,input,bottom,frame.receivedElapsedRealtimeMs)
            } else {
                val delta=if(bottom.eligible && target!=null) bottom.thighMedian!!-target!! else null
                val direct=if(referenceFree) SquatReferenceFreeDepth.assess(bottom,viewConfirmed) else null
                val result=when {
                    direct!=null -> direct.result
                    !viewConfirmed -> SquatDepthScore(SquatDepthState.UNKNOWN,null,"side_view_not_confirmed")
                    !modelAvailable -> SquatDepthScore(SquatDepthState.UNKNOWN,null,"reference_model_unavailable")
                    referenceStatus==SquatReferenceStatus.LOST -> SquatDepthScore(SquatDepthState.UNKNOWN,null,"reference_lost")
                    else -> referenceModel!!.relativeScore(delta,bottom.eligible)
                }
                reps+=SquatCoachRep(reps.size+1,event,input,result,
                    if(referenceFree) null else SquatReferenceDecision(bottom,target,delta,support.map { it.number },establishedAt),
                    direct)
                if(reps.size>=8) {
                    assessmentClosedAt=event.confirmedAtMs
                    observer.finish()?.let(events::add)
                }
            }
        }
    }

    private fun collectReference(event: CurlCycleObservation, quality: SquatDepthInput,
        bottom: SquatThighInput, received: Long) {
        val model=checkNotNull(referenceModel)
        val knee=kneeModel?.let { SquatDepthMath.assess(quality.feature,quality.eligible,it.parameters) }
        val thigh=model.absoluteScore(bottom.thighMedian,bottom.eligible)
        val reason=when {
            !quality.eligible || !bottom.eligible -> "reference_measurement_uncertain"
            event.startExtensionDegrees<model.minimumEndpointKnee ||
                (event.endExtensionDegrees ?: 0.0)<model.minimumEndpointKnee -> "reference_return_to_standing"
            knee?.state!=SquatDepthState.REFERENCE_DEPTH || thigh.state!=SquatDepthState.REFERENCE_DEPTH -> "reference_depth_not_confirmed"
            support.isNotEmpty() && abs(support.last().bottom.thighMedian!!-bottom.thighMedian!!)>model.maximumReferenceDifference -> "reference_depths_differ_repeat"
            else -> "reference_candidate_accepted"
        }
        val accepted=reason=="reference_candidate_accepted" || reason=="reference_depths_differ_repeat"
        val attempt=SquatReferenceAttempt(attempts.size+1,event,quality,bottom,knee,thigh,accepted,reason)
        attempts+=attempt;referenceEventReceived=received;contextIssue=reason
        if(accepted) {
            if(reason=="reference_depths_differ_repeat") support.clear()
            support+=attempt
            if(support.size==2) {
                target=SquatBottomGeometry.median(support.map { it.bottom.thighMedian!! })
                establishedAt=event.confirmedAtMs;contextIssue=null
            }
        }
    }

    fun noteSpeech(attempt: SquatSpeechAttempt) {
        if(finished==null && attempt.sessionId==id) speech+=attempt
    }

    fun finish(reason: String): SquatCoachRecord {
        finished?.let { return it }
        observer.finish()?.let(events::add)
        return SquatCoachRecord(schemaVersion=if(referenceFree) "squat-coach-v3" else "squat-coach-v2",sessionId=id,side=side.wireName,
            startedAtEpochMs=epochMs,device=device.toMap(),sideViewConfirmed=viewConfirmed,
            featureVersion=if(referenceFree) SquatReferenceFreeDepth.FEATURE else SquatReferenceModel.FEATURE,
            model=if(referenceFree) null else kneeModel?.info,modelLoadIssue=if(referenceFree) null else modelIssue,
            endReason=reason,detectedReps=count,observations=events.toList(),reps=reps.toList(),
            frames=frames.toList(),speechAttempts=speech.toList(),referenceModel=if(referenceFree) null else referenceModel?.info,
            depthReference=if(referenceFree) null else snapshot(),referenceAttempts=if(referenceFree) emptyList() else attempts.toList(),
            assessmentClosedAtMs=assessmentClosedAt,depthRule=if(referenceFree) SquatReferenceFreeDepth.info else null,
            motionValidation=if(validateStandingMotion) SquatMotionGuard.info else null).also { finished=it }
    }
}

/** Briefly stable clear tracking for guidance; it does not certify the camera view. */
class SquatTrackingReadiness {
    private var since: Long?=null;private var last: Long?=null;private var count=0
    fun reset() { since=null;last=null;count=0 }
    fun advance(time: Long, leg: SquatLegMeasurement): Boolean {
        val previous=last
        if(previous!=null && time<=previous) return false
        if(leg.issue!=null || leg.confidence<.8) { reset();return false }
        if(previous==null || time-previous>400) { since=time;count=0 }
        count++;last=time
        return count>=3 && time-checkNotNull(since)>=300
    }
}
