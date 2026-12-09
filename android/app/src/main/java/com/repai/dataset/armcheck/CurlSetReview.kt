package com.repai.dataset.armcheck

/** User-facing values derived only from FINAL decisions; never a second assessor. */
data class CurlIssueReview(val title: String, val flagged: Int, val checked: Int, val unknown: Int) {
    val result: String get() = when {
        checked == 0 -> "Could not assess this check"
        flagged > 0 -> "$flagged ${if (flagged == 1) "rep needs" else "reps need"} attention"
        else -> "No issue found in checked reps"
    }
    val coverage: String get() = "$checked checked · $unknown could not be assessed"
}

data class CurlSetReview(
    val count: Int,
    val target: Int,
    val details: String,
    val message: String,
    val issues: List<CurlIssueReview>,
    val nextSet: String,
    val notes: List<String>
) {
    companion object {
        fun from(record: CurlCoachRecord): CurlSetReview {
            val span = if (record.frames.size < 2) 0L else
                record.frames.last().observation.timestampMs - record.frames.first().observation.timestampMs
            val details = "${record.activeArm.replaceFirstChar { it.uppercase() }} arm · ${CurlDemoPresentation.time(span)} recorded"
            val countOnly = record.setup == CurlCoachSetup.COUNT_ONLY
            val unavailable = record.coachingPolicyId != null && record.learnedModel == null
            fun issue(title: String, select: (CurlFormResult) -> CurlIssueResult): CurlIssueReview {
                val states = record.reps.map { select(it.assessment).state }
                return CurlIssueReview(title, states.count { it == CurlIssueState.PRESENT },
                    states.count { it != CurlIssueState.UNKNOWN }, states.count { it == CurlIssueState.UNKNOWN })
            }
            val issues = if (countOnly || unavailable || record.detectedReps == 0) emptyList() else listOf(
                issue("Arm straightening") { it.incompleteExtension },
                issue("Upper-arm steadiness") { it.elbowMovement })
            val notes = mutableListOf<String>()
            if (record.videoIssue != null) notes += "Video could not be saved. Recorded pose replay is available where tracking was sufficient."
            if (issues.any { it.unknown > 0 })
                notes += "Could not assess means the view, movement ending or measurements were uncertain. Those reps are not labelled correct."
            if (record.unfinishedCycleAtEnd)
                notes += "An unfinished movement was left out of the count."
            if (record.endReason != "manual_finish")
                notes += "The set stopped automatically or was interrupted. Its final movement may not have been assessed."
            if (issues.isNotEmpty()) notes += "Feedback assumes a fixed side view. These two checks do not cover every form error."
            val nextSet = when {
                countOnly -> "For form feedback, choose a fixed side view with your working arm nearest the camera."
                unavailable -> "Restart the app before your next set to try loading form coaching again. Your rep count is saved."
                record.detectedReps == 0 -> "Keep your working arm visible. Hold it down briefly, then curl and lower with control."
                issues[0].flagged > 0 -> "Lower the weight a little further with control."
                issues[1].flagged > 0 -> "Keep your upper arm steady by your side."
                issues.any { it.unknown > 0 } -> "Keep a steady side view and finish lowering before you tap Finish."
                else -> "Keep the same controlled pace and fixed side view."
            }
            val message = when {
                countOnly -> "Count-only set · form coaching was off"
                unavailable -> "Form coaching was unavailable for this set"
                record.detectedReps == 0 -> "No reps counted in this set"
                record.detectedReps >= record.targetReps -> "Rep target reached"
                else -> "Set saved"
            }
            return CurlSetReview(record.detectedReps, record.targetReps, details, message, issues, nextSet, notes)
        }
    }
}
