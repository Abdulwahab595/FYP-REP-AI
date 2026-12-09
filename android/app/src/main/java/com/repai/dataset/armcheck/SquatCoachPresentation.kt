package com.repai.dataset.armcheck

data class SquatSetSummary(val count: Int, val assessed: Int, val shallow: Int,
    val reference: Int, val unknown: Int, val next: String)

object SquatCoachPresentation {
    fun summary(record: SquatCoachRecord): SquatSetSummary {
        val shallow=record.reps.count { it.result.state==SquatDepthState.SHALLOW }
        val reference=record.reps.count { it.result.state==SquatDepthState.REFERENCE_DEPTH }
        val unknown=record.reps.size-shallow-reference
        val next=when {
            record.schemaVersion=="squat-coach-v3" -> when {
                shallow>0 -> "Aim for thighs roughly parallel to the floor, with control and within a comfortable range."
                unknown>0 -> "Keep a steady side view, your feet visible, and return to standing after each squat."
                record.detectedReps==0 -> "Stand tall briefly, then squat and return to standing."
                else -> "Keep the same controlled pace and depth."
            }
            record.schemaVersion=="squat-coach-v2" && record.depthReference?.status==SquatReferenceStatus.COLLECTING -> "Set two reliable, consistent complete reference reps before your working set."
            record.schemaVersion=="squat-coach-v2" && record.depthReference?.status==SquatReferenceStatus.LOST -> "Start a new set to establish a fresh depth target from the same fixed side view."
            record.schemaVersion=="squat-coach-v2" && record.referenceModel==null -> "Restart the app to try loading depth feedback. Counting remains available."
            record.schemaVersion=="squat-coach-v2" && shallow>0 -> "Aim for your reference depth with control, within a comfortable range."
            record.model==null -> "Restart the app before the next set to try loading depth feedback. Counting remains available."
            shallow>0 -> "Try a little more depth, with control and within a comfortable range."
            unknown>0 -> "Keep a steady side view, your feet visible, and finish standing before Finish."
            record.detectedReps==0 -> "Stand tall briefly, then squat and return to standing."
            else -> "Keep the same controlled pace and comfortable depth."
        }
        return SquatSetSummary(record.detectedReps,shallow+reference,shallow,reference,unknown,next)
    }

    fun trackingDetails(record: SquatCoachRecord): String {
        val frames=record.frames
        val span=if(frames.size>1) frames.last().timestampMs-frames.first().timestampMs else 0
        val rate=if(span>0) (frames.size-1)*1000.0/span else 0.0
        val inference=if(frames.isNotEmpty()) frames.map { it.inferenceMs }.average() else 0.0
        return "${"%.1f".format(rate)} observations/s · ${"%.0f".format(inference)} ms mean inference\n"+
            "${record.device["final_delegate"] ?: "unknown"} · ${frames.size} saved observations\n"+
            "${record.video?.frameCount ?: 0} video frames · ${record.videoFramesDropped} skipped while encoder busy\n"+
            (record.videoIssue ?: "Video saved when available")
    }
}

data class SquatVoiceCue(val kind: String, val text: String, val repNumber: Int?=null)

/** Latest completed rep only; uncertainty never becomes a form correction. */
class SquatCoachSpeechPolicy {
    private var sessionId: String?=null
    private var lastRep=0
    private var ready=false
    private var target=false
    private var lastCorrection: Long?=null

    fun next(live: SquatCoachLive, now: Long): SquatVoiceCue? {
        if (!live.recording || live.sessionId==null) return null
        if (sessionId!=live.sessionId) {
            sessionId=live.sessionId;lastRep=0;ready=false;target=false;lastCorrection=null
        }
        if (live.count>=8 && !target) {
            target=true
            lastRep=maxOf(lastRep,live.count)
            ready=true
            return SquatVoiceCue("TARGET_REACHED","Eight counted. Stand tall, then tap Finish.")
        }
        if (!ready && live.armed && live.count==0) {
            ready=true
            return SquatVoiceCue("READY","Ready. Begin your squats.")
        }
        if (live.count>0) ready=true
        val rep=live.latest ?: return null
        if (rep.number<=lastRep) return null
        lastRep=rep.number
        if (rep.result.state!=SquatDepthState.SHALLOW || now-live.latestReceivedAtMs !in 0L..2000L) return null
        if (lastCorrection?.let { now-it<8000 }==true) return null
        lastCorrection=now
        return SquatVoiceCue("SHALLOW_DEPTH","Try a little more depth, with control.")
    }
}
