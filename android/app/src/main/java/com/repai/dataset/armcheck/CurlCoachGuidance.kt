package com.repai.dataset.armcheck

data class CurlLiveMessage(val text: String, val needsAttention: Boolean)

/** Presentation only. Does not infer camera angle, classify form or change counting. */
object CurlCoachGuidance {
    fun setupSteps(side: ActiveArm) = listOf(
        "1. Put the phone on a tripod or firm support. Keep it still.",
        "2. Turn your ${side.wireName} side toward the camera. Show your shoulder, elbow, hand and hip.",
        "3. Curl only your ${side.wireName} arm. Start with that arm lowered and stay side-on."
    )

    fun voiceStatus(enabled: Boolean, initializing: Boolean, ready: Boolean): String = when {
        !enabled -> "Voice off · follow the on-screen guidance"
        initializing -> "Preparing voice…"
        ready -> "Voice on · adjust your phone's media volume"
        else -> "Voice unavailable · follow the on-screen guidance"
    }

    fun canTestVoice(enabled: Boolean, initializing: Boolean, ready: Boolean, busy: Boolean, resumed: Boolean) =
        enabled && !initializing && ready && !busy && resumed

    fun live(side: ActiveArm?, qualityIssue: String?, otherArmVisible: Boolean,
             recording: Boolean, armed: Boolean, count: Int, setup: CurlCoachSetup,
             modelUnavailable: Boolean, finishState: CurlFinishState, assessment: CurlFormResult?,
             elapsedMs: Long, assessmentAtElapsedMs: Long): CurlLiveMessage {
        val coaching = setup == CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW
        val recent = assessment?.takeIf { recording && elapsedMs - assessmentAtElapsedMs in 0..6000 }
        return when {
            side == null -> CurlLiveMessage("Choose the arm you will curl with.", false)
            qualityIssue != null -> CurlLiveMessage(
                CurlDemoPresentation.guidance(side, qualityIssue, otherArmVisible, recording, armed), true)
            recording && coaching && modelUnavailable ->
                CurlLiveMessage("Form coaching is unavailable. You can still count and save this set.", true)
            recording && count >= 8 -> CurlLiveMessage(CurlCoachPresentation.finishGuidance(finishState),
                finishState != CurlFinishState.READY && finishState != CurlFinishState.NO_PENDING_RETURN)
            coaching && recent?.correction != null -> CurlLiveMessage("Rep ${recent.cycleId}: ${recent.correction}", true)
            coaching && recent != null && (recent.incompleteExtension.state == CurlIssueState.UNKNOWN ||
                recent.elbowMovement.state == CurlIssueState.UNKNOWN) ->
                CurlLiveMessage("Rep ${recent.cycleId}: some checks are uncertain. Keep a steady side view.", true)
            else -> CurlLiveMessage(CurlDemoPresentation.guidance(side, null, otherArmVisible, recording, armed), false)
        }
    }
}
