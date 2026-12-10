package com.repai.dataset.armcheck

/** Presentation of saved final decisions only. No feature extraction or new assessment. */
internal data class CoachSummaryCheck(
    val title: String,
    val attentionReps: List<Int>,
    val assessed: Int,
    val unknown: Int
) {
    val flagged get()=attentionReps.size
    val result get()=when {
        assessed==0 -> "Could not assess this check"
        flagged>0 -> "$flagged ${if(flagged==1) "rep needs" else "reps need"} attention"
        else -> "No issue found in checked reps"
    }
    val coverage get()="$assessed checked · $unknown unassessed"
    val repList get()=if(attentionReps.isEmpty()) "" else
        "${if(attentionReps.size==1) "Rep" else "Reps"} ${attentionReps.joinToString(", ")}"
}

internal data class CoachSetSummary(
    val exercise: String,
    val count: Int,
    val target: Int,
    val details: String,
    val message: String,
    val checks: List<CoachSummaryCheck>,
    val nextSet: String,
    val notes: List<String>
) {
    val reviewHint get()=if(checks.any { it.flagged>0 })
        "Review opens a rep needing attention when its replay is available."
        else "Compare your saved movement with the movement guide."

    companion object {
        private fun countMessage(count: Int,target: Int)=when {
            count==0 -> "No reps counted in this set"
            count>=target -> "Rep target reached"
            else -> "Set saved"
        }

        fun from(record: CurlCoachRecord): CoachSetSummary {
            val existing=CurlSetReview.from(record)
            val checks=existing.issues.mapIndexed { index,issue ->
                val flagged=record.reps.filter { rep ->
                    (if(index==0) rep.assessment.incompleteExtension else rep.assessment.elbowMovement).state==CurlIssueState.PRESENT
                }.map { it.returned.cycleId }
                CoachSummaryCheck(issue.title,flagged,issue.checked,issue.unknown)
            }
            return CoachSetSummary("Bicep curl",existing.count,existing.target,existing.details,
                existing.message,checks,existing.nextSet,existing.notes)
        }

        fun from(record: SquatCoachRecord): CoachSetSummary {
            val existing=SquatCoachPresentation.summary(record)
            val notes=mutableListOf<String>()
            if(existing.unknown>0) notes+="Unassessed reps are not labelled correct. The view or movement measurements were uncertain."
            if(record.observations.any { it.reason==SquatMotionGuard.REJECTION_REASON })
                notes+="A small movement could not be confirmed as a squat and was left out of the count."
            if(record.observations.any { it.status!=CurlCycleObservationStatus.COMPLETED && it.reason!=SquatMotionGuard.REJECTION_REASON })
                notes+="An interrupted or unfinished movement was left out of the count."
            if(record.schemaVersion=="squat-coach-v2") {
                notes+="This saved set used a personal depth reference."
                when(record.depthReference?.status) {
                    SquatReferenceStatus.COLLECTING -> notes+="Depth setup was not completed."
                    SquatReferenceStatus.LOST -> notes+="The depth target was lost. Earlier saved checks are retained."
                    else -> Unit
                }
            } else if(record.schemaVersion!="squat-coach-v3") notes+="This is a saved result from an earlier depth assessment."
            notes+="Checks squat depth from the selected side view. Other squat form errors are not assessed here."
            if(record.video==null || record.videoIssue!=null) notes+="Video was unavailable. Saved pose replay is used where tracking was sufficient."
            val span=if(record.frames.size<2) 0L else (record.frames.last().timestampMs-record.frames.first().timestampMs).coerceAtLeast(0)
            val check=CoachSummaryCheck(if(record.schemaVersion=="squat-coach-v2") "Depth against your reference" else "Squat depth",
                record.reps.filter { it.result.state==SquatDepthState.SHALLOW }.map { it.number },existing.assessed,existing.unknown)
            return CoachSetSummary("Squat",record.detectedReps,record.targetReps,
                "${record.side.replaceFirstChar { it.uppercase() }} side · ${CurlDemoPresentation.time(span)} recorded",
                countMessage(record.detectedReps,record.targetReps),if(record.reps.isEmpty()) emptyList() else listOf(check),existing.next,notes)
        }

        fun from(record: ShoulderCoachRecord): CoachSetSummary {
            val flagged=record.reps.filter { it.result.state==ShoulderExtensionState.INCOMPLETE_EXTENSION }.map { it.number }
            val assessed=record.reps.count { it.result.state!=ShoulderExtensionState.UNKNOWN }
            val unknown=record.reps.size-assessed
            val hasUneven=record.schemaVersion=="shoulder-coach-v2"
            val unevenReps=record.reps.filter { it.uneven?.result?.state==ShoulderUnevenState.UNEVEN_PRESS }.map { it.number }
            val unevenAssessed=record.reps.count { it.uneven?.result?.state in setOf(ShoulderUnevenState.NO_UNEVEN_PRESS,ShoulderUnevenState.UNEVEN_PRESS) }
            val unevenUnknown=if(hasUneven) record.reps.size-unevenAssessed else 0
            val next=when {
                flagged.isNotEmpty() && unevenReps.isNotEmpty() -> CoachCorrectionText.SHOULDER_BOTH
                flagged.isNotEmpty() -> CoachCorrectionText.SHOULDER_EXTENSION
                unevenReps.isNotEmpty() -> CoachCorrectionText.SHOULDER_UNEVEN
                unknown+unevenUnknown>0 -> "Keep both arms clearly visible for the next set."
                record.detectedReps==0 -> "Hold the bent-arm starting position briefly, then press and return with control."
                else -> "Keep the same controlled movement."
            }
            val notes=mutableListOf<String>()
            if(unknown+unevenUnknown>0) notes+="Unassessed reps are not labelled correct. The view or movement measurements were uncertain."
            if(hasUneven) notes+="Checks upward arm extension and uneven press from the front view. A rep can have both issues. Other form errors are not assessed here."
            else {
                notes+="Checks upward arm extension from the front view. Other shoulder-press form errors are not assessed here."
                notes+="Uneven press was not checked in this saved set."
            }
            if(record.observations.any { it.status!=com.repai.dataset.rep.ShoulderPressMotionStatus.COMPLETED })
                notes+="An interrupted or unfinished movement was left out of the count."
            if(record.video==null || record.videoIssue!=null) notes+="Video was unavailable. Saved pose replay is used where tracking was sufficient."
            val span=if(record.frames.size<2) 0L else (record.frames.last().timestampMs-record.frames.first().timestampMs).coerceAtLeast(0)
            return CoachSetSummary("Shoulder press",record.detectedReps,record.targetReps,
                "Both arms · ${CurlDemoPresentation.time(span)} recorded",countMessage(record.detectedReps,record.targetReps),
                if(record.reps.isEmpty()) emptyList() else buildList {
                    add(CoachSummaryCheck("Upward arm extension",flagged,assessed,unknown))
                    if(hasUneven) add(CoachSummaryCheck("Uneven press",unevenReps,unevenAssessed,unevenUnknown))
                },next,notes)
        }
    }
}
