package com.repai.dataset.armcheck

object SquatReferencePresentation {
    fun stage(live: SquatCoachLive, referenceFree: Boolean=false): String=if(live.count>=8) "SET COMPLETE · TAP FINISH"
        else if(referenceFree) "YOUR SET · SQUAT DEPTH" else when(live.depthReference?.snapshot?.status) {
        SquatReferenceStatus.COLLECTING -> "SET DEPTH · ${live.depthReference.snapshot.supportAttemptNumbers.size} / 2 reference reps"
        SquatReferenceStatus.READY -> "YOUR SET · REFERENCE-DEPTH COACH"
        SquatReferenceStatus.LOST -> "YOUR SET · DEPTH TARGET LOST"
        else -> "YOUR SET · COUNT ONLY"
    }

    fun counter(live: SquatCoachLive, referenceFree: Boolean=false): String = if(!referenceFree && live.depthReference?.snapshot?.status==SquatReferenceStatus.COLLECTING)
        "${live.depthReference.snapshot.supportAttemptNumbers.size} / 2" else "${live.count} / 8"

    fun status(live: SquatCoachLive, referenceFree: Boolean=false): String {
        val reference=live.depthReference
        if(live.count>=8) return "Eight working reps counted · tap Finish to save."
        if(reference?.snapshot?.status==SquatReferenceStatus.LOST)
            return "Depth target lost. Finish, then start again to set a fresh target."
        if(!live.legReady) return "${live.trackedSide?.wireName?.replaceFirstChar { it.uppercase() } ?: "Selected"} leg unclear. Check the side selection and keep hip, knee and ankle visible."
        if(!live.armed && !live.active) return "Stand tall and still briefly."
        if(reference?.snapshot?.status==SquatReferenceStatus.COLLECTING) return when(reference.latestAttempt?.reason) {
            "reference_measurement_uncertain" -> "Reference tracking was unclear. Repeat a complete rep with the leg visible."
            "reference_depths_differ_repeat" -> "Depths differed. Repeat the same comfortable complete depth."
            "reference_depth_not_confirmed" -> "Reference depth was not confirmed. Repeat your comfortable complete rep."
            "reference_return_to_standing" -> "Return to standing after each reference rep."
            else -> "First, two comfortable complete reference squats. These are separate from your set."
        }
        return if(referenceFree) "Squat with control, then return to standing." else "Match your reference depth, with control."
    }

    fun repLine(rep: SquatCoachRep): String="Rep ${rep.number}: "+when(rep.result.state) {
        SquatDepthState.SHALLOW -> if(rep.referenceFreeDecision!=null) "stopped above the depth range" else "stopped short of your reference depth"
        SquatDepthState.REFERENCE_DEPTH -> if(rep.referenceFreeDecision!=null) "reached the depth range" else "matched the reference-depth range"
        SquatDepthState.UNKNOWN -> if(rep.result.reason=="reference_lost") "unassessed — depth target lost" else "depth could not be assessed"
    }
}

/** Completed-rep corrections while the set continues, with freshness and cooldown. */
class SquatReferenceSpeechPolicy(private val referenceFree: Boolean=false) {
    private var sessionId: String?=null
    private var ready=false
    private var lastAttempt=0
    private var referenceAnnounced=false
    private var lostAnnounced=false
    private var targetAnnounced=false
    private var lastRep=0
    private var lastCorrection: Long?=null
    private var lastReferenceRetry: Long?=null

    private fun fresh(now: Long, received: Long)=now-received in 0L..2000L

    fun next(live: SquatCoachLive, now: Long): SquatVoiceCue? {
        val id=live.sessionId ?: return null
        if(!live.recording) return null
        if(sessionId!=id) {
            sessionId=id;ready=false;lastAttempt=0;referenceAnnounced=false;lostAnnounced=false
            targetAnnounced=false;lastRep=0;lastCorrection=null;lastReferenceRetry=null
        }
        val reference=live.depthReference
        if(!referenceFree && reference==null) return null
        if(reference?.snapshot?.status==SquatReferenceStatus.COLLECTING) {
            val attempt=reference.latestAttempt
            if(attempt!=null && attempt.number>lastAttempt) {
                lastAttempt=attempt.number;ready=true
                if(!fresh(now,reference.eventReceivedAtMs)) return null
                if(attempt.reason=="reference_candidate_accepted")
                    return SquatVoiceCue("REFERENCE_ONE","One reference saved. Repeat the same comfortable complete depth.",attempt.number)
                if(lastReferenceRetry?.let { now-it<8000 }==true) return null
                lastReferenceRetry=now
                val text=when(attempt.reason) {
                    "reference_measurement_uncertain" -> "Keep your selected leg visible and repeat a complete reference rep."
                    "reference_return_to_standing" -> "Stand tall after your reference rep, then repeat."
                    "reference_depths_differ_repeat" -> "Those depths differed. Repeat the same comfortable complete depth."
                    else -> "Reference depth was not confirmed. Repeat a controlled complete reference rep."
                }
                return SquatVoiceCue("REFERENCE_RETRY",text,attempt.number)
            }
            if(!ready && live.armed && live.legReady) {
                ready=true
                return SquatVoiceCue("READY","Ready. First, two comfortable complete reference squats.")
            }
            return null
        }
        if(reference?.snapshot?.status==SquatReferenceStatus.READY && !referenceAnnounced) {
            referenceAnnounced=true;ready=true
            if(live.count==0 && fresh(now,reference.eventReceivedAtMs))
                return SquatVoiceCue("REFERENCE_READY","Depth target set. Pause briefly, then begin your exercise set.")
        }
        if(reference?.snapshot?.status==SquatReferenceStatus.LOST && !lostAnnounced) {
            lostAnnounced=true
            if(fresh(now,reference.eventReceivedAtMs)) {
                if(live.count>=8) { targetAnnounced=true;lastRep=live.count
                    return SquatVoiceCue("TARGET_REFERENCE_LOST","Eight counted. Depth target was lost. Finish and set it again.") }
                return SquatVoiceCue("REFERENCE_LOST","Depth target lost. Finish this set and set your reference again.")
            }
        }
        if(reference?.snapshot?.status==SquatReferenceStatus.UNAVAILABLE && !ready && live.armed && live.legReady) {
            ready=true
            return SquatVoiceCue("COUNT_ONLY","Ready. Counting only. Depth feedback is unavailable.")
        }
        if(referenceFree && !ready && live.count==0 && live.armed && live.legReady) {
            ready=true
            return SquatVoiceCue("READY","Ready. Begin your squats.")
        }
        val rep=live.latest ?: return null
        if(rep.number<=lastRep) return null
        lastRep=rep.number
        val isFresh=fresh(now,live.latestReceivedAtMs)
        if(live.count>=8 && !targetAnnounced) {
            targetAnnounced=true
            if(referenceFree && !isFresh) return null
            if(isFresh && rep.result.state==SquatDepthState.SHALLOW) {
                lastCorrection=now
                return SquatVoiceCue("SHALLOW_TARGET",if(referenceFree)
                    "Eight counted. Go a little lower with control on your next set. Tap Finish."
                    else "Eight counted. Go a little lower with control, toward your reference depth. Then tap Finish.",rep.number)
            }
            return SquatVoiceCue("TARGET_REACHED",if(rep.result.state==SquatDepthState.UNKNOWN)
                "Eight counted. Some depth checks were unclear. Tap Finish." else "Eight counted. Stand tall, then tap Finish.",rep.number)
        }
        if(!isFresh || rep.result.state!=SquatDepthState.SHALLOW) return null
        if(lastCorrection?.let { now-it<8000 }==true) return null
        lastCorrection=now
        return SquatVoiceCue("SHALLOW_DEPTH",if(referenceFree) "Go a little lower with control."
            else "Go a little lower with control, toward your reference depth.",rep.number)
    }
}
