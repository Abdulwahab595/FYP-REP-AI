package com.repai.dataset.armcheck

/** Adapts saved v1/v2 working reps; setup attempts do not enter the rep picker. */
internal object SquatMovementReview {
    fun from(record: SquatCoachRecord): CurlMovementReview? {
        val side=SquatSide.entries.firstOrNull { it.wireName==record.side } ?: return null
        val replayJoints=setOf(0,7,8,11,12,13,14,15,16,23,24,25,26,27,28,29,30,31,32)
        val reps=record.reps.map { rep ->
            val motion=rep.motion
            val window=record.frames.filter { it.timestampMs in motion.startMs..motion.endMs }
                .distinctBy { it.timestampMs }.sortedBy { it.timestampMs }
            val geometry=window.firstOrNull()?.geometry
            val clip=if(geometry==null || geometry.processedWidth<=0 || geometry.processedHeight<=0 || window.size<2) null else {
                val videoStart=record.video?.positionMs(motion.startMs)?.takeIf { record.video.positionMs(motion.endMs)!=null }
                val frames=window.map { frame ->
                    val points=if(frame.geometry!=geometry) emptyList() else frame.landmarks.mapNotNull { p ->
                        if(p.index !in replayJoints) return@mapNotNull null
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
                    motion.endMs-motion.startMs,frames,videoStart,
                    (motion.flexionPeakMs-motion.startMs).takeIf { it>0 && it<motion.endMs-motion.startMs })
            }
            val state=when(rep.result.state) {
                SquatDepthState.SHALLOW -> CurlIssueState.PRESENT
                SquatDepthState.REFERENCE_DEPTH -> CurlIssueState.NOT_OBSERVED
                SquatDepthState.UNKNOWN -> CurlIssueState.UNKNOWN
            }
            CurlReplayRep(rep.number,state,CurlIssueState.UNKNOWN,
                if(state==CurlIssueState.PRESENT) when(record.schemaVersion) {
                    "squat-coach-v3" -> CoachCorrectionText.SQUAT_DEPTH
                    "squat-coach-v2" -> CoachCorrectionText.SQUAT_REFERENCE_DEPTH
                    else -> CoachCorrectionText.SQUAT_GENERIC_DEPTH
                } else null,clip)
        }
        val initial=reps.firstOrNull { it.flagged && it.clip!=null } ?: reps.firstOrNull { it.clip!=null } ?: return null
        return CurlMovementReview(side.wireName,record.detectedReps,initial.number,reps,record.video?.fileName,"squat_depth")
    }
}
