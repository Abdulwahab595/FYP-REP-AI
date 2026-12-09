package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class CurlLearnedModelsTest {
    private fun bytes() = checkNotNull(javaClass.getResourceAsStream("/curl_issue_models_v1.json")).use { it.readBytes() }
    private fun models() = CurlLearnedModels.parse(bytes())

    @Test fun packagedModelsRetainTrainingIdentityAndCannotEnableSpeech() {
        val info=models().info
        assertEquals(400,info.trainingUniqueReps);assertEquals(50,info.trainingUniqueSessions)
        assertEquals("experimental_logging_only",info.mode);assertFalse(info.controlsSpokenFeedback)
        assertEquals(CurlLearnedModels.EXPECTED_ASSET_SHA256,info.assetSha256)
        assertEquals("02bb357f3e9b72738b6a633a42232672978b20c1c13fb50995145387c44d67c4",info.trainingSourceFingerprint)
        try { CurlLearnedModels.parse(bytes()+byteArrayOf(32));fail("Changed model bytes accepted") }
        catch (_: IllegalArgumentException) { }
    }

    @Test fun sixSessionReplaysLogModelsWithoutChangingCountingOrCoaching() {
        val model=models();var repCount=0
        val finishWindows=checkNotNull(javaClass.getResourceAsStream("/curl_finish_learned_expectations.json"))
            .bufferedReader().use { JsonParser.parseReader(it).asJsonObject.getAsJsonArray("windows") }
        assertEquals(1,finishWindows.size())
        var revisedWindows=0
        for (item in CurlLearnedInputTest.fixture().getAsJsonArray("clips")) {
            val clip=item.asJsonObject;val obs=CurlLearnedInputTest.observations(clip)
            val id=clip["name"].asString
            val base=CurlCoachSession(ActiveArm.RIGHT,id,1,emptyMap(),CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW)
            val logged=CurlCoachSession(ActiveArm.RIGHT,id,1,emptyMap(),CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW,learnedModels=model)
            for (o in obs) {
                val a=base.append(o);val b=logged.append(o)
                assertEquals(a.count,b.count);assertEquals(a.armed,b.armed);assertEquals(a.qualityIssue,b.qualityIssue)
                assertEquals(a.finalized.map { it.assessment },b.finalized.map { it.assessment })
            }
            val finish=clip["finish_elapsed_realtime_ms"].asLong
            val a=base.finish("manual_finish",finish);val b=logged.finish("manual_finish",finish)
            assertEquals(a.detectedReps,b.detectedReps);assertEquals(a.reps.map { it.assessment },b.reps.map { it.assessment })
            assertEquals(a.reps.map { it.returned },b.reps.map { it.returned })
            assertEquals(model.info,b.learnedModel)
            assertTrue(b.assessmentMethod.contains("experimental_trained_logging"))
            for (rep in b.reps) {
                val learned=checkNotNull(rep.learned)
                assertEquals(id,learned.sessionId);assertEquals("right",learned.activeArm)
                assertEquals(rep.returned.cycleId,learned.cycleId);assertFalse(learned.controlsSpokenFeedback)
                for (result in listOf(learned.incompleteExtension,learned.upperArmMovement)) {
                    if (result.reasons.isNotEmpty()) assertEquals(CurlLearnedDecision.UNASSESSED,result.decision)
                    if (rep.returned.status==ReturnAssessmentStatus.UNKNOWN) {
                        assertNull(result.logit);assertEquals(CurlLearnedDecision.UNASSESSED,result.decision)
                    }
                }
                val window=clip.getAsJsonArray("windows").single { it.asJsonObject["cycle_id"].asInt==rep.returned.cycleId }.asJsonObject
                // Keep the original v0.6 input fixture immutable. Only this
                // independently audited Finish-v2 window has new expectations.
                val revised=finishWindows.singleOrNull { it.asJsonObject["clip"].asString==id &&
                    it.asJsonObject["cycle_id"].asInt==rep.returned.cycleId }?.asJsonObject
                if (revised!=null) {
                    revisedWindows++
                    assertEquals("AbdulIncompleteRangeCurl.mp4",id)
                    assertEquals(8,rep.returned.cycleId)
                    assertEquals("UNKNOWN",window["status"].asString)
                    assertEquals(ReturnAssessmentStatus.RESOLVED,rep.returned.status)
                    assertEquals(revised["start_ms"].asLong,rep.returned.observedCycle.startMs)
                    assertEquals(revised["end_ms"].asLong,rep.returned.returnTimestampMs)
                }
                for ((issue,result) in listOf("incomplete_extension" to learned.incompleteExtension,"upper_arm_movement" to learned.upperArmMovement)) {
                    val expected=(revised?:window).getAsJsonObject("expected")[issue].asJsonObject
                    if (expected["feature"].isJsonNull) assertNull(result.input.feature)
                    else assertEquals(expected["feature"].asDouble,result.input.feature!!,1e-8)
                    if (revised!=null) {
                        assertEquals(expected["quality_screen_passes"].asBoolean,result.input.qualityScreenPasses)
                        assertEquals(expected.getAsJsonArray("reasons").map { it.asString },result.reasons)
                    }
                }
                // Review cautions are external evidence; live setup cannot detect them.
                if (window["view_caution"]?.asBoolean==true) {
                    val caution=model.evaluate(id,ActiveArm.RIGHT,rep.returned,obs,true,true)
                    assertEquals(CurlLearnedDecision.UNASSESSED,caution.incompleteExtension.decision)
                    assertEquals(CurlLearnedDecision.UNASSESSED,caution.upperArmMovement.decision)
                }
                repCount++
            }
            val json=JsonParser.parseString(CurlCoachJson.encode(b)).asJsonObject
            assertEquals(model.info.assetSha256,json.getAsJsonObject("learned_model")["asset_sha256"].asString)
            assertTrue(json.getAsJsonArray("reps").all { !it.asJsonObject["learned"].isJsonNull })
            assertSame(b,logged.finish("manual_finish",finish+1000))
        }
        assertEquals(40,repCount)
        assertEquals(1,revisedWindows)
    }

    @Test fun countOnlyNeverProducesAnEligibleLearnedDecision() {
        val clip=CurlLearnedInputTest.fixture().getAsJsonArray("clips")[0].asJsonObject
        val session=CurlCoachSession(ActiveArm.RIGHT,"count-only",1,emptyMap(),learnedModels=models())
        CurlLearnedInputTest.observations(clip).forEach(session::append)
        val record=session.finish("manual_finish",clip["finish_elapsed_realtime_ms"].asLong)
        assertEquals(6,record.detectedReps)
        record.reps.forEach { rep ->
            val learned=checkNotNull(rep.learned)
            for (result in listOf(learned.incompleteExtension,learned.upperArmMovement)) {
                assertEquals(CurlLearnedDecision.UNASSESSED,result.decision)
                assertTrue(result.reasons.contains("side_view_not_confirmed"))
            }
            assertNull(rep.assessment.correction)
        }
    }

    @Test fun absentModelIsRecordedAndDoesNotPreventNormalSession() {
        val clip=CurlLearnedInputTest.fixture().getAsJsonArray("clips")[0].asJsonObject
        val session=CurlCoachSession(ActiveArm.RIGHT,"missing",1,emptyMap(),CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW,
            learnedModelLoadIssue="learned_asset_validation_failed")
        CurlLearnedInputTest.observations(clip).forEach(session::append)
        val record=session.finish("manual_finish",clip["finish_elapsed_realtime_ms"].asLong)
        assertEquals(6,record.detectedReps);assertNull(record.learnedModel)
        assertTrue(record.reps.all { it.learned==null })
        assertTrue(CurlCoachPresentation.summary(record).contains("unavailable"))
    }

    @Test fun selectedLeftSessionKeepsItsPhysicalIdentity() {
        val clip=CurlLearnedInputTest.fixture().getAsJsonArray("clips")[0].asJsonObject
        fun mirror(a: ArmAngles)=ArmAngles(a.rightElbow,null,a.rightShoulder,null)
        val left=CurlLearnedInputTest.observations(clip).map { o -> o.copy(
            landmarks=o.landmarks.filter { it.index in ActiveArm.RIGHT.joints }.map { it.copy(index=it.index-1) },
            normalizedAngles=mirror(o.normalizedAngles),pixelScaledAngles=mirror(o.pixelScaledAngles)) }
        val session=CurlCoachSession(ActiveArm.LEFT,"left-routing-only",1,emptyMap(),CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW,learnedModels=models())
        left.forEach(session::append)
        val record=session.finish("manual_finish",clip["finish_elapsed_realtime_ms"].asLong)
        assertEquals(6,record.detectedReps)
        record.reps.forEach {
            val learned=checkNotNull(it.learned)
            assertEquals("left",learned.activeArm);assertEquals("left",learned.incompleteExtension.input.activeArm)
        }
    }
}
