package com.repai.dataset.armcheck

import com.repai.dataset.rep.ShoulderPressMotionEvent
import com.repai.dataset.rep.ShoulderPressMotionStatus
import org.junit.Assert.*
import org.junit.Test

class CoachSetSummaryTest {
    private fun squat()=checkNotNull(javaClass.getResourceAsStream("/squat_review_phone_v17.json"))
        .bufferedReader().use { SquatCoachJson.decode(it.readText()) }

    private fun press(vararg states: ShoulderExtensionState): ShoulderCoachRecord {
        val motion=ShoulderPressMotionEvent(ShoulderPressMotionStatus.COMPLETED,"saved",0,300,600,600,0,70.0,150.0,70.0,7)
        val reps=states.mapIndexed { index,state -> ShoulderCoachRep(index+1,motion,
            ShoulderExtensionInput(null,false,listOf("not_rescored"),0,0),
            ShoulderExtensionScore(state,null,"saved_final_result")) }
        return ShoulderCoachRecord(sessionId="press_1_summary",startedAtEpochMs=0,device=emptyMap(),
            frontViewConfirmed=true,model=null,modelLoadIssue=null,endReason="manual_finish",
            detectedReps=reps.size,observations=emptyList(),reps=reps,frames=emptyList(),
            speechAttempts=emptyList(),assessmentClosedAtMs=null)
    }

    @Test fun savedSquatFlagsKeepTheirRepNumbersAndExcludeUnknownsFromCoverage() {
        val summary=CoachSetSummary.from(squat())
        val check=summary.checks.single()
        assertEquals(8,summary.count)
        assertEquals(listOf(1,3,5),check.attentionReps)
        assertEquals(4,check.assessed)
        assertEquals(4,check.unknown)
        assertEquals("Reps 1, 3, 5",check.repList)
        assertTrue(summary.notes.any { it.contains("not labelled correct") })
    }

    @Test fun shoulderSummaryUsesFinalResultsEvenWithoutScoringInputs() {
        val summary=CoachSetSummary.from(press(ShoulderExtensionState.REFERENCE_EXTENSION,
            ShoulderExtensionState.INCOMPLETE_EXTENSION,ShoulderExtensionState.UNKNOWN))
        val check=summary.checks.single()
        assertEquals(listOf(2),check.attentionReps)
        assertEquals(2,check.assessed)
        assertEquals(1,check.unknown)
        assertEquals("Rep 2",check.repList)
        assertEquals("Press upward with control and straighten your arms further.",summary.nextSet)
    }

    @Test fun entirelyUnassessedAndEmptyShoulderSetsCannotShowClearResults() {
        val unknown=CoachSetSummary.from(press(ShoulderExtensionState.UNKNOWN,ShoulderExtensionState.UNKNOWN))
        assertEquals("Could not assess this check",unknown.checks.single().result)
        assertEquals(0,unknown.checks.single().assessed)
        assertEquals(2,unknown.checks.single().unknown)
        val empty=CoachSetSummary.from(press())
        assertTrue(empty.checks.isEmpty())
        assertEquals("No reps counted in this set",empty.message)
    }

    @Test fun countOnlyCurlRetainsItsModeAndDoesNotCreateFormResults() {
        val record=CurlCoachSession(ActiveArm.LEFT,"summary",0,emptyMap(),CurlCoachSetup.COUNT_ONLY)
            .finish("manual_finish",0)
        val summary=CoachSetSummary.from(record)
        assertTrue(summary.checks.isEmpty())
        assertEquals("Count-only set · form coaching was off",summary.message)
        assertTrue(summary.details.startsWith("Left arm"))
    }

    @Test fun curlUsesSavedCycleNumbersAndFinalUnknownVetoRatherThanRawRules() {
        val models=CurlLearnedModels.parse(checkNotNull(javaClass.getResourceAsStream("/curl_issue_models_v1.json")).readBytes())
        val base=CurlCoachSession(ActiveArm.RIGHT,"summary",0,emptyMap(),CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW,
            learnedModels=models,coachingMode=CurlCoachingMode.MODEL_RULE_AGREEMENT).finish("manual_finish",0)
        val cycle=CurlCycleObservation(CurlCycleObservationStatus.COMPLETED,null,0,1000,2000,2400,
            170.0,40.0,170.0,130.0,130.0,25,100,
            CurlCycleEndpointEvidence.STABLE_ENDPOINT,CurlCycleEndpointEvidence.STABLE_ENDPOINT)
        val final=CurlFormResult(7,CurlFormProfile(),CurlIssueResult(CurlIssueState.UNKNOWN,"final_veto"),
            CurlIssueResult(CurlIssueState.PRESENT,"saved_final"))
        val rep=CurlCoachRep("summary","right",CurlReturnAssessment(7,cycle,ReturnAssessmentStatus.RESOLVED,
            "saved",170.0,2000,2400),null,final,
            ruleAssessment=final.copy(incompleteExtension=CurlIssueResult(CurlIssueState.PRESENT,"raw_rule")))
        val summary=CoachSetSummary.from(base.copy(detectedReps=1,reps=listOf(rep)))
        assertTrue(summary.checks[0].attentionReps.isEmpty())
        assertEquals(1,summary.checks[0].unknown)
        assertEquals(listOf(7),summary.checks[1].attentionReps)
    }

    @Test fun directAndPreviousSquatResultsKeepTheirOwnDepthContext() {
        val old=squat()
        assertEquals("Depth against your reference",CoachSetSummary.from(old).checks.single().title)
        val direct=CoachSetSummary.from(old.copy(schemaVersion="squat-coach-v3",referenceModel=null,
            depthReference=null,referenceAttempts=null))
        assertEquals("Squat depth",direct.checks.single().title)
        assertEquals(listOf(1,3,5),direct.checks.single().attentionReps)
        assertFalse(direct.notes.any { it.contains("personal depth reference") })
    }
}
