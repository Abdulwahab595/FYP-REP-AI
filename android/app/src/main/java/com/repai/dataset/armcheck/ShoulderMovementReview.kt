package com.repai.dataset.armcheck

/** Replays saved results and source landmarks; never runs a new form prediction. */
internal object ShoulderMovementReview {
    fun from(record: ShoulderCoachRecord): CurlMovementReview? {
        val reps=record.reps.map { rep ->
            val motion=rep.motion
            val window=record.frames.filter { it.timestampMs in motion.startMs..motion.endMs }
                .distinctBy { it.timestampMs }.sortedBy { it.timestampMs }
            val geometry=window.firstOrNull()?.geometry
            val clip=if(geometry==null || geometry.processedWidth<=0 || geometry.processedHeight<=0 || window.size<2) null else {
                val videoStart=record.video?.positionMs(motion.startMs)?.takeIf { record.video.positionMs(motion.endMs)!=null }
                val frames=window.map { frame ->
                    val points=if(frame.geometry!=geometry) emptyList() else frame.landmarks.mapNotNull { p ->
                        if(p.index !in setOf(0,7,8,11,12,13,14,15,16,23,24)) return@mapNotNull null
                        val x=p.x ?: return@mapNotNull null;val y=p.y ?: return@mapNotNull null
                        if(x !in 0.0..1.0 || y !in 0.0..1.0) return@mapNotNull null
                        val confidence=minOf(p.visibility?.takeIf { it in 0.0..1.0 } ?: 0.0,
                            p.presence?.takeIf { it in 0.0..1.0 } ?: 0.0)
                        CurlReplayPoint(p.index,x,y,confidence)
                    }
                    CurlReplayFrame(frame.timestampMs-motion.startMs,points)
                }
                CurlReplayClip(if(videoStart!=null) record.video!!.width else geometry.processedWidth,
                    if(videoStart!=null) record.video!!.height else geometry.processedHeight,
                    motion.endMs-motion.startMs,frames,videoStart)
            }
            val state=when(rep.result.state) {
                ShoulderExtensionState.INCOMPLETE_EXTENSION -> CurlIssueState.PRESENT
                ShoulderExtensionState.REFERENCE_EXTENSION -> CurlIssueState.NOT_OBSERVED
                ShoulderExtensionState.UNKNOWN -> CurlIssueState.UNKNOWN
            }
            val uneven=when(rep.uneven?.result?.state) {
                ShoulderUnevenState.UNEVEN_PRESS -> CurlIssueState.PRESENT
                ShoulderUnevenState.NO_UNEVEN_PRESS -> CurlIssueState.NOT_OBSERVED
                ShoulderUnevenState.UNKNOWN -> CurlIssueState.UNKNOWN
                null -> null
            }
            CurlReplayRep(rep.number,state,CurlIssueState.UNKNOWN,
                ShoulderCoachPresentation.correction(rep),clip,uneven)
        }
        val initial=reps.firstOrNull { it.flagged && it.clip!=null } ?: reps.firstOrNull { it.clip!=null } ?: return null
        return CurlMovementReview("both",record.detectedReps,initial.number,reps,record.video?.fileName,"shoulder_press")
    }
}
