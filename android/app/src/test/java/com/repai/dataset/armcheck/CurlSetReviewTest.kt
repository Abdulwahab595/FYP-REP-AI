package com.repai.dataset.armcheck

import org.junit.Assert.*
import org.junit.Test

class CurlSetReviewTest {
    private val clear = CurlIssueState.NOT_OBSERVED
    private val unknown = CurlIssueState.UNKNOWN
    private val flagged = CurlIssueState.PRESENT
    private fun record(vararg outcomes: Pair<CurlIssueState, CurlIssueState>): CurlCoachRecord {
        val models = CurlLearnedModels.parse(checkNotNull(javaClass.getResourceAsStream("/curl_issue_models_v1.json")).readBytes())
        val base = CurlCoachSession(ActiveArm.RIGHT, "review", 0, emptyMap(),
            CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW, learnedModels = models,
            coachingMode = CurlCoachingMode.MODEL_RULE_AGREEMENT).finish("manual_finish", 0)
        val cycle = CurlCycleObservation(CurlCycleObservationStatus.COMPLETED, null, 0, 1000, 2000, 2400,
            170.0, 40.0, 170.0, 130.0, 130.0, 25, 100,
            CurlCycleEndpointEvidence.STABLE_ENDPOINT, CurlCycleEndpointEvidence.STABLE_ENDPOINT)
        val reps = outcomes.mapIndexed { i, (extension, movement) ->
            val final = CurlFormResult(i + 1, CurlFormProfile(), CurlIssueResult(extension, "final"), CurlIssueResult(movement, "final"))
            CurlCoachRep("review", "right",
                CurlReturnAssessment(i + 1, cycle, ReturnAssessmentStatus.RESOLVED, "test", 170.0, 2000, 2400),
                null, final, ruleAssessment = final.copy(incompleteExtension = CurlIssueResult(flagged, "raw_rule")))
        }
        return base.copy(detectedReps = outcomes.size, reps = reps)
    }

    @Test fun finalUnknownVetoIsNotReplacedByRawRuleAndClearCoverageExcludesUnknown() {
        val review = CurlSetReview.from(record(clear to clear, unknown to clear))
        assertEquals(CurlIssueReview("Arm straightening", 0, 1, 1), review.issues[0])
        assertEquals(2, review.issues[1].checked)
        assertFalse(review.nextSet.contains("let your arm straighten further"))
        assertTrue(review.notes.any { it.contains("not labelled correct") })
    }

    @Test fun zeroAndEntirelyUnassessedSetsNeverShowAnAllClearResult() {
        val empty = CurlSetReview.from(record())
        assertEquals(0, empty.count)
        assertTrue(empty.issues.isEmpty())
        assertEquals("No reps counted in this set", empty.message)
        val unassessed = CurlSetReview.from(record(unknown to unknown, unknown to unknown))
        assertTrue(unassessed.issues.all { it.checked == 0 && it.unknown == 2 && it.result == "Could not assess this check" })
        assertTrue(unassessed.nextSet.contains("side view"))
    }

    @Test fun mixedFlagsRetainBothChecksButOfferOneConsistentNextSetTip() {
        val review = CurlSetReview.from(record(flagged to clear, clear to flagged, unknown to flagged))
        assertEquals(CurlIssueReview("Arm straightening", 1, 2, 1), review.issues[0])
        assertEquals(CurlIssueReview("Upper-arm steadiness", 2, 3, 0), review.issues[1])
        assertEquals("Lower with control and let your arm straighten further.", review.nextSet)
        val movementOnly = CurlSetReview.from(record(clear to flagged))
        assertEquals("Keep your upper arm steady by your side.", movementOnly.nextSet)
    }

    @Test fun countOnlyAndMissingModelCannotShowResidualFormClaims() {
        val raw = record(flagged to flagged)
        val countOnly = CurlSetReview.from(raw.copy(setup = CurlCoachSetup.COUNT_ONLY))
        assertTrue(countOnly.issues.isEmpty())
        assertTrue(countOnly.message.contains("form coaching was off"))
        val unavailable = CurlSetReview.from(raw.copy(learnedModel = null))
        assertTrue(unavailable.issues.isEmpty())
        assertTrue(unavailable.message.contains("unavailable"))
        assertEquals(1, unavailable.count)
    }

    @Test fun extraRepIsNotCappedAtTargetAndFinalClearDoesNotBecomeFlagged() {
        val outcomes = List(8) { flagged to clear } + (clear to clear)
        val review = CurlSetReview.from(record(*outcomes.toTypedArray()))
        assertEquals(9, review.count)
        assertEquals(8, review.target)
        assertEquals(8, review.issues[0].flagged)
        assertEquals(9, review.issues[0].checked)
    }

    @Test fun unfinishedAndInterruptedWarningsSurviveWithTheRecordedCount() {
        val review = CurlSetReview.from(record(clear to clear).copy(
            activeArm = "left", unfinishedCycleAtEnd = true, endReason = "app_backgrounded"))
        assertEquals(1, review.count)
        assertTrue(review.details.startsWith("Left arm"))
        assertTrue(review.notes.any { it.contains("left out of the count") })
        assertTrue(review.notes.any { it.contains("interrupted") })
        assertTrue(review.notes.any { it.contains("do not cover every form error") })
    }
}
