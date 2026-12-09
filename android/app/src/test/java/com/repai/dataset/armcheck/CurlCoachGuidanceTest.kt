package com.repai.dataset.armcheck

import org.junit.Assert.*
import org.junit.Test

class CurlCoachGuidanceTest {
    private val flagged = CurlFormResult(2, CurlFormProfile(),
        CurlIssueResult(CurlIssueState.PRESENT, "rule_and_model_agree_issue"),
        CurlIssueResult(CurlIssueState.NOT_OBSERVED, "rule_and_model_agree_no_issue"))
    private fun message(issue: String? = null, recording: Boolean = true, count: Int = 2,
                        setup: CurlCoachSetup = CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW,
                        unavailable: Boolean = false, assessment: CurlFormResult? = flagged,
                        elapsed: Long = 2000, assessedAt: Long = 1000,
                        finish: CurlFinishState = CurlFinishState.NO_PENDING_RETURN) =
        CurlCoachGuidance.live(ActiveArm.RIGHT, issue, true, recording, true, count, setup,
            unavailable, finish, assessment, elapsed, assessedAt)

    @Test fun trackingLossTakesPriorityOverCorrectionModelFailureAndTarget() {
        val x = message(issue = "selected_arm_visibility_low", count = 8, unavailable = true)
        assertTrue(x.text.contains("Right arm unclear"))
        assertTrue(x.needsAttention)
        assertFalse(x.text.contains("let your arm straighten further"))
    }

    @Test fun finalCorrectionIsHighlightedOnlyWhileFreshAndRecording() {
        val x = message(elapsed = 7000)
        assertEquals("Rep 2: Lower with control and let your arm straighten further.", x.text)
        assertTrue(x.needsAttention)
        for (y in listOf(message(elapsed = 7001), message(elapsed = 999), message(recording = false))) {
            assertFalse(y.text.contains("let your arm straighten further"))
            assertFalse(y.needsAttention)
        }
    }

    @Test fun uncertaintyIsExplicitWithoutPretendingTheRepIsCorrect() {
        val uncertain = flagged.copy(incompleteExtension = CurlIssueResult(CurlIssueState.UNKNOWN, "rule_model_disagreement"))
        val x = message(assessment = uncertain)
        assertTrue(x.text.contains("uncertain"))
        assertTrue(x.needsAttention)
        assertFalse(x.text.contains("let your arm straighten further"))
        val clear = message(assessment = uncertain.copy(incompleteExtension = CurlIssueResult(CurlIssueState.NOT_OBSERVED, "clear")))
        assertTrue(clear.text.contains("Tracking your right arm"))
        assertFalse(clear.text.contains("correct"))
    }

    @Test fun countOnlyAndUnavailableModelsCannotLeakACorrection() {
        val countOnly = message(setup = CurlCoachSetup.COUNT_ONLY, unavailable = true)
        assertTrue(countOnly.text.contains("Tracking your right arm"))
        assertFalse(countOnly.needsAttention)
        val failed = message(unavailable = true)
        assertTrue(failed.text.contains("unavailable"))
        assertTrue(failed.needsAttention)
        assertFalse(failed.text.contains("let your arm straighten further"))
    }

    @Test fun targetShowsActualFinishReadinessInsteadOfStaleCorrection() {
        for (state in CurlFinishState.values()) {
            val x = message(count = 8, finish = state)
            assertEquals(CurlCoachPresentation.finishGuidance(state), x.text)
            assertFalse(x.text.contains("Rep 2"))
        }
        assertFalse(message(count = 9, finish = CurlFinishState.READY).needsAttention)
        assertTrue(message(count = 8, finish = CurlFinishState.SETTLE_RETURN).needsAttention)
    }

    @Test fun idleVoiceSampleRequiresAnAvailableEnabledEngineAndForegroundIdleUi() {
        assertTrue(CurlCoachGuidance.canTestVoice(true, false, true, false, true))
        assertFalse(CurlCoachGuidance.canTestVoice(true, false, true, true, true)) // set/countdown/save/export
        assertFalse(CurlCoachGuidance.canTestVoice(true, false, true, false, false)) // background
        assertFalse(CurlCoachGuidance.canTestVoice(false, false, true, false, true))
        assertFalse(CurlCoachGuidance.canTestVoice(true, true, false, false, true))
        assertFalse(CurlCoachGuidance.canTestVoice(true, false, false, false, true))
        assertEquals("Preparing voice…", CurlCoachGuidance.voiceStatus(true, true, false))
        assertTrue(CurlCoachGuidance.voiceStatus(true, false, false).contains("unavailable"))
        assertTrue(CurlCoachGuidance.voiceStatus(false, false, true).contains("Voice off"))
    }
}
