package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class CurlCoachingPolicyTest {
    private fun models() = CurlLearnedModels.parse(checkNotNull(javaClass.getResourceAsStream("/curl_issue_models_v1.json")).readBytes())
    private val cycle = CurlCycleObservation(CurlCycleObservationStatus.COMPLETED,null,0,1000,2000,2400,
        170.0,40.0,170.0,130.0,130.0,25,100,CurlCycleEndpointEvidence.STABLE_ENDPOINT,CurlCycleEndpointEvidence.STABLE_ENDPOINT)
    private val returned = CurlReturnAssessment(1,cycle,ReturnAssessmentStatus.RESOLVED,"test",170.0,2000,2400)
    private fun rule(state: CurlIssueState) = CurlIssueResult(state,"test_rule")
    private fun rules(extension: CurlIssueState, movement: CurlIssueState = CurlIssueState.UNKNOWN) =
        CurlFormResult(1,CurlFormProfile(),rule(extension),rule(movement))
    private fun prediction(state: CurlLearnedDecision, issue: CurlLearnedIssue): CurlLearnedIssueResult {
        val uncertain=state==CurlLearnedDecision.UNASSESSED
        val positive=state==CurlLearnedDecision.POSITIVE
        val reasons=if(uncertain) listOf("required_joint_confidence") else emptyList()
        val input=CurlLearnedInput(1,issue,"right",100.0,!uncertain,reasons,30,100)
        return CurlLearnedIssueResult(input,if(positive) 1.0 else -1.0,positive,state,reasons)
    }
    private fun learned(extension: CurlLearnedDecision, movement: CurlLearnedDecision = CurlLearnedDecision.UNASSESSED) =
        CurlLearnedRepResult("test", "right",1,models().info.id,
            prediction(extension,CurlLearnedIssue.INCOMPLETE_EXTENSION),prediction(movement,CurlLearnedIssue.UPPER_ARM_MOVEMENT))
    private fun combine(r: CurlFormResult,l: CurlLearnedRepResult?) =
        CurlCoachingPolicy.assess("test",ActiveArm.RIGHT,returned,r,l,models().info,true)

    @Test fun everyRuleModelPairHasThePredeclaredConservativeOutcome() {
        val expected=listOf(
            Triple(CurlIssueState.PRESENT,CurlLearnedDecision.POSITIVE,CurlIssueState.PRESENT),
            Triple(CurlIssueState.PRESENT,CurlLearnedDecision.NEGATIVE,CurlIssueState.UNKNOWN),
            Triple(CurlIssueState.PRESENT,CurlLearnedDecision.UNASSESSED,CurlIssueState.UNKNOWN),
            Triple(CurlIssueState.NOT_OBSERVED,CurlLearnedDecision.POSITIVE,CurlIssueState.UNKNOWN),
            Triple(CurlIssueState.NOT_OBSERVED,CurlLearnedDecision.NEGATIVE,CurlIssueState.NOT_OBSERVED),
            Triple(CurlIssueState.NOT_OBSERVED,CurlLearnedDecision.UNASSESSED,CurlIssueState.UNKNOWN),
            Triple(CurlIssueState.UNKNOWN,CurlLearnedDecision.POSITIVE,CurlIssueState.UNKNOWN),
            Triple(CurlIssueState.UNKNOWN,CurlLearnedDecision.NEGATIVE,CurlIssueState.UNKNOWN),
            Triple(CurlIssueState.UNKNOWN,CurlLearnedDecision.UNASSESSED,CurlIssueState.UNKNOWN))
        for((r,m,want) in expected) {
            val actual=combine(rules(r,r),learned(m,m))
            assertEquals(want,actual.incompleteExtension.state);assertEquals(want,actual.elbowMovement.state)
            assertEquals(want==CurlIssueState.PRESENT,actual.correction!=null)
        }
    }

    @Test fun modelDisagreementVetoesARuleCorrectionAndCanNeverDeclareThatRepClear() {
        val r=rules(CurlIssueState.PRESENT)
        assertNotNull(r.correction)
        val final=combine(r,learned(CurlLearnedDecision.NEGATIVE))
        assertEquals("rule_model_disagreement",final.incompleteExtension.reason)
        assertEquals(CurlIssueState.UNKNOWN,final.incompleteExtension.state)
        assertNull(final.correction)
        val speech=CurlSpeechPolicy().next("test",1,null,final,1000,1000,1000)
        assertNull(speech)
    }

    @Test fun missingModelsBadSetupUnresolvedReturnAndMismatchedIdentityAbstain() {
        val r=rules(CurlIssueState.PRESENT,CurlIssueState.PRESENT)
        val l=learned(CurlLearnedDecision.POSITIVE,CurlLearnedDecision.POSITIVE)
        val invalid=listOf(l.copy(sessionId="another"),l.copy(activeArm="left"),l.copy(cycleId=2),l.copy(modelId="wrong"))
        for(x in invalid+listOf(null)) assertNull(combine(r,x).correction)
        assertNull(CurlCoachingPolicy.assess("test",ActiveArm.RIGHT,returned,r,l,models().info,false).correction)
        assertNull(CurlCoachingPolicy.assess("test",ActiveArm.RIGHT,returned.copy(status=ReturnAssessmentStatus.UNKNOWN),r,l,models().info,true).correction)
        assertNull(CurlCoachingPolicy.assess("test",ActiveArm.RIGHT,returned,r,l,null,true).correction)
        assertNull(CurlCoachingPolicy.assess("test",ActiveArm.RIGHT,returned,r,l,models().info.copy(assetSha256="wrong"),true).correction)
    }

    @Test fun aForcedScoreOrInvalidIssueEvidenceCannotBecomeACorrectionAndOtherIssueRemainsIndependent() {
        val r=rules(CurlIssueState.PRESENT,CurlIssueState.PRESENT)
        val l=learned(CurlLearnedDecision.POSITIVE,CurlLearnedDecision.POSITIVE)
        val good=l.incompleteExtension
        val bad=listOf(
            good.copy(reasons=listOf("required_joint_confidence")),
            good.copy(input=good.input.copy(qualityScreenPasses=false)),
            good.copy(input=good.input.copy(reasons=listOf("observation_gap"))),
            good.copy(input=good.input.copy(activeArm="left")),
            good.copy(input=good.input.copy(cycleId=2)),
            good.copy(input=good.input.copy(issue=CurlLearnedIssue.UPPER_ARM_MOVEMENT)),
            good.copy(input=good.input.copy(feature=Double.NaN)),
            good.copy(logit=Double.NaN),good.copy(logit=null),good.copy(logit=-1.0),
            good.copy(forcedPositiveForAudit=false),good.copy(decision=CurlLearnedDecision.UNASSESSED))
        for(p in bad) {
            val final=combine(r,l.copy(incompleteExtension=p))
            assertEquals(CurlIssueState.UNKNOWN,final.incompleteExtension.state)
            assertEquals(CurlIssueState.PRESENT,final.elbowMovement.state)
            assertEquals("Keep your upper arm steady by your side.",final.correction)
        }
    }

    @Test fun realSessionsPreserveCountsReturnsRulesAndModelNumbersWhileUsingOneFinalDecision() {
        var total=0
        for(item in CurlLearnedInputTest.fixture().getAsJsonArray("clips")) {
            val c=item.asJsonObject;val id=c["name"].asString;val m=models()
            fun session(mode:CurlCoachingMode)=CurlCoachSession(ActiveArm.RIGHT,id,0,emptyMap(),
                CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW,learnedModels=m,coachingMode=mode)
            val base=session(CurlCoachingMode.RULES_WITH_MODEL_LOGGING)
            val live=session(CurlCoachingMode.MODEL_RULE_AGREEMENT)
            for(o in CurlLearnedInputTest.observations(c)) {
                val a=base.append(o);val b=live.append(o)
                assertEquals(a.count,b.count);assertEquals(a.pendingReturn,b.pendingReturn)
                assertEquals(a.qualityIssue,b.qualityIssue)
                assertEquals(a.finalized.map { it.returned },b.finalized.map { it.returned })
                assertEquals(a.finalized.map { it.assessment },b.finalized.map { it.ruleAssessment })
            }
            val time=c["finish_elapsed_realtime_ms"].asLong
            val a=base.finish("manual_finish",time);val b=live.finish("manual_finish",time)
            assertEquals(a.detectedReps,b.detectedReps);assertEquals(a.observations,b.observations);assertEquals(a.frames,b.frames)
            assertEquals("curl-coach-v2",b.schemaVersion);assertEquals(CurlCoachingPolicy.ID,b.coachingPolicyId)
            assertEquals(CurlCoachingPolicy.RUNTIME_MODE,b.learnedModel!!.mode);assertTrue(b.learnedModel!!.controlsSpokenFeedback)
            for((old,rep) in a.reps.zip(b.reps)) {
                assertEquals(old.returned,rep.returned);assertEquals(old.measurements,rep.measurements)
                assertEquals(old.assessment,rep.ruleAssessment)
                assertEquals(old.learned!!.copy(controlsSpokenFeedback=true),rep.learned)
                for((r,p,result) in listOf(
                    Triple(old.assessment.incompleteExtension.state,rep.learned!!.incompleteExtension.decision,rep.assessment.incompleteExtension.state),
                    Triple(old.assessment.elbowMovement.state,rep.learned!!.upperArmMovement.decision,rep.assessment.elbowMovement.state))) {
                    val expected=when {
                        r==CurlIssueState.PRESENT && p==CurlLearnedDecision.POSITIVE -> CurlIssueState.PRESENT
                        r==CurlIssueState.NOT_OBSERVED && p==CurlLearnedDecision.NEGATIVE -> CurlIssueState.NOT_OBSERVED
                        else -> CurlIssueState.UNKNOWN
                    }
                    assertEquals(expected,result)
                }
                total++
            }
            val summary=CurlCoachPresentation.summary(b)
            val issues=b.reps.map { it.assessment.incompleteExtension.state }
            assertTrue(summary.contains("Incomplete straightening: ${issues.count { it==CurlIssueState.PRESENT }} flagged / ${issues.count { it!=CurlIssueState.UNKNOWN }} assessed"))
            assertFalse(summary.contains("still use the existing coach"))
            val json=JsonParser.parseString(CurlCoachJson.encode(b)).asJsonObject
            assertEquals(CurlCoachingPolicy.ID,json["coaching_policy_id"].asString)
            assertTrue(json.getAsJsonArray("reps").all { !it.asJsonObject["rule_assessment"].isJsonNull })
        }
        assertEquals(40,total)
    }

    @Test fun missingModelAndCountOnlyStillCountButProduceNoFormCues() {
        val c=CurlLearnedInputTest.fixture().getAsJsonArray("clips").first().asJsonObject
        for(countOnly in listOf(false,true)) {
            val session=CurlCoachSession(ActiveArm.RIGHT,"test",0,emptyMap(),
                if(countOnly) CurlCoachSetup.COUNT_ONLY else CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW,
                learnedModels=if(countOnly) models() else null,learnedModelLoadIssue=if(countOnly) null else "load_failed",
                coachingMode=CurlCoachingMode.MODEL_RULE_AGREEMENT)
            CurlLearnedInputTest.observations(c).forEach(session::append)
            val record=session.finish("manual_finish",c["finish_elapsed_realtime_ms"].asLong)
            assertTrue(record.detectedReps>0)
            record.reps.forEach { assertNull(it.assessment.correction);assertEquals(CurlIssueState.UNKNOWN,it.assessment.incompleteExtension.state) }
            if(countOnly) { assertFalse(record.learnedModel!!.controlsSpokenFeedback);assertTrue(CurlCoachPresentation.summary(record).contains("Form coaching was off")) }
            else assertTrue(CurlCoachPresentation.summary(record).contains("Form coaching was unavailable"))
        }
    }

    @Test fun speechAttemptsAreAuditableButCannotFabricateCuesOrCrossSessionBoundaries() {
        val c=CurlLearnedInputTest.fixture().getAsJsonArray("clips").single { it.asJsonObject["name"].asString=="AbdulIncompleteRangeCurl.mp4" }.asJsonObject
        val session=CurlCoachSession(ActiveArm.RIGHT,"test",0,emptyMap(),CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW,
            learnedModels=models(),coachingMode=CurlCoachingMode.MODEL_RULE_AGREEMENT)
        var logged:CurlSpeechAttempt?=null
        for(o in CurlLearnedInputTest.observations(c)) {
            val step=session.append(o)
            for(rep in step.finalized) if(logged==null && rep.assessment.correction!=null) {
                val attempt=CurlSpeechAttempt("test",CurlVoiceCue(CurlVoiceCueKind.FORM_CORRECTION,rep.returned.cycleId,
                    rep.assessment.correction!!),o.receivedElapsedRealtimeMs,"queued_by_tts",0)
                assertFalse(session.appendSpeechAttempt(attempt.copy(sessionId="wrong")))
                assertFalse(session.appendSpeechAttempt(attempt.copy(cue=attempt.cue.copy(text="Made-up correction"))))
                assertTrue(session.appendSpeechAttempt(attempt));logged=attempt
            }
        }
        assertNotNull(logged)
        val record=session.finish("manual_finish",c["finish_elapsed_realtime_ms"].asLong)
        assertEquals(listOf(logged),record.speechAttempts)
        assertEquals("dispatch_attempts_only_no_playback_confirmation",record.speechEvidence)
        assertFalse(session.appendSpeechAttempt(logged!!))
    }
}
