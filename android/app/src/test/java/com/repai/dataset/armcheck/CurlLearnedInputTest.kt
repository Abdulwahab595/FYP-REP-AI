package com.repai.dataset.armcheck

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class CurlLearnedInputTest {
    companion object {
        fun fixture(): JsonObject = checkNotNull(CurlLearnedInputTest::class.java.getResourceAsStream("/curl_learned_observation_parity.json"))
            .bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        fun observations(clip: JsonObject): List<ArmObservation> {
            val gson = GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create()
            return clip.getAsJsonArray("observations").map { gson.fromJson(it, ArmObservation::class.java) }
        }
    }

    @Test fun rawObservationFeaturesAndQualityMatchPythonOnSixRecordings() {
        var comparisons = 0
        for (item in fixture().getAsJsonArray("clips")) {
            val clip = item.asJsonObject; val obs = observations(clip)
            val side = ActiveArm.values().single { it.wireName == clip["side"].asString }
            for (element in clip.getAsJsonArray("windows")) {
                val w = element.asJsonObject
                for (issue in CurlLearnedIssue.values()) {
                    val expected = w.getAsJsonObject("expected")[issue.key].asJsonObject
                    val actual = CurlLearnedInputAdapter.extract(obs,side,issue,w["cycle_id"].asInt,w["start_ms"].asLong,
                        w["end_ms"].takeUnless { it.isJsonNull }?.asLong, w["status"].asString == "RESOLVED",
                        w["view_caution"]?.asBoolean ?: false)
                    val name = clip["name"].asString+"/"+actual.cycleId+"/"+issue.key
                    assertEquals(name, expected["quality_screen_passes"].asBoolean, actual.qualityScreenPasses)
                    assertEquals(name, expected.getAsJsonArray("reasons").map { it.asString }, actual.reasons)
                    if (expected["feature"].isJsonNull) assertNull(name,actual.feature)
                    else assertEquals(name, expected["feature"].asDouble, actual.feature!!, 1e-8)
                    if (expected.has("samples")) assertEquals(name,expected["samples"].asInt,actual.samples)
                    if (expected.has("maximum_gap_ms")) assertEquals(name,expected["maximum_gap_ms"].asLong,actual.maximumGapMs)
                    comparisons++
                }
            }
        }
        assertEquals(80, comparisons)
    }

    private fun trace(): List<ArmObservation> = listOf(170.0,170.0,160.0,140.0,100.0,60.0,40.0,60.0,90.0,110.0,130.0,130.0)
        .mapIndexed { i,v -> ArmObservation(i*100L,i*100000000L,i*100L,
            FrameGeometry(480,640,0,480,640),ActiveArm.RIGHT.joints.map { LandmarkSample(it,.5,.5,null,.99,.99) },
            ArmAngles(null,v,null,10.0+i),ArmAngles(null,null,null,null)) }

    private fun extract(obs: List<ArmObservation>, issue: CurlLearnedIssue, end: Long? = 1100, resolved: Boolean = true, caution: Boolean = false) =
        CurlLearnedInputAdapter.extract(obs,ActiveArm.RIGHT,issue,1,400,end,resolved,caution)

    @Test fun weakPreWindowWristBlocksExtensionButNotUpperArm() {
        val obs=trace().mapIndexed { i,o -> if (i==1) o.copy(landmarks=o.landmarks.map { if (it.index==16) it.copy(visibility=.79) else it }) else o }
        val extension=extract(obs,CurlLearnedIssue.INCOMPLETE_EXTENSION)
        assertNotNull(extension.feature);assertFalse(extension.qualityScreenPasses)
        assertEquals(listOf("required_joint_confidence"),extension.reasons)
        assertTrue(extract(obs,CurlLearnedIssue.UPPER_ARM_MOVEMENT).qualityScreenPasses)
    }

    @Test fun requiredAnglesAndJointsAreIndependentOfOtherIssueAndHiddenArm() {
        val original=trace()
        val movement=original.map { it.copy(normalizedAngles=it.normalizedAngles.copy(rightElbow=null,leftElbow=Double.NaN),
            landmarks=it.landmarks.filter { p -> p.index!=16 }) }
        assertEquals(extract(original,CurlLearnedIssue.UPPER_ARM_MOVEMENT),extract(movement,CurlLearnedIssue.UPPER_ARM_MOVEMENT))
        assertNull(extract(movement,CurlLearnedIssue.INCOMPLETE_EXTENSION).feature)
        val extension=original.map { it.copy(normalizedAngles=it.normalizedAngles.copy(rightShoulder=null),
            landmarks=it.landmarks.filter { p -> p.index!=24 }) }
        assertEquals(extract(original,CurlLearnedIssue.INCOMPLETE_EXTENSION),extract(extension,CurlLearnedIssue.INCOMPLETE_EXTENSION))
    }

    @Test fun leftSelectionUsesOnlyLeftDataAndQuality() {
        val right=trace();val left=right.map { it.copy(landmarks=it.landmarks.map { p -> p.copy(index=p.index-1) },
            normalizedAngles=ArmAngles(it.normalizedAngles.rightElbow,null,it.normalizedAngles.rightShoulder,null)) }
        for (issue in CurlLearnedIssue.values()) {
            val expected=extract(right,issue)
            val actual=CurlLearnedInputAdapter.extract(left,ActiveArm.LEFT,issue,1,400,1100,true)
            assertEquals(expected.feature,actual.feature);assertEquals(expected.reasons,actual.reasons)
            assertEquals("left",actual.activeArm)
        }
    }

    @Test fun unresolvedOrInvalidBoundsNeverCreateAFeature() {
        val obs=trace();val issue=CurlLearnedIssue.INCOMPLETE_EXTENSION
        assertEquals(listOf("unresolved_return"),extract(obs,issue,null,false).reasons)
        assertNull(extract(obs,issue,1101).feature)
        assertNull(extract(obs,issue,300).feature)
        val duplicate=obs.toMutableList();duplicate[2]=duplicate[2].copy(timestampMs=100)
        assertEquals(listOf("invalid_timestamps"),extract(duplicate,issue).reasons)
    }

    @Test fun viewGapsAndOutOfFrameEvidenceBlockEligibility() {
        val obs=trace();val issue=CurlLearnedIssue.UPPER_ARM_MOVEMENT
        assertFalse(extract(obs,issue,caution=true).qualityScreenPasses)
        val gap=obs.mapIndexed { i,o -> if (i>=6) o.copy(timestampMs=o.timestampMs+401) else o }
        assertTrue(extract(gap,issue,1501).reasons.contains("observation_gap"))
        val outside=obs.mapIndexed { i,o -> if (i==1) o.copy(landmarks=o.landmarks.map { it.copy(x=1.01) }) else o }
        assertTrue(extract(outside,issue).reasons.contains("required_joint_out_of_frame_or_missing"))
    }

    @Test fun futureMeasurementsDoNotChangeAnEarlierWindow() {
        val original=trace()
        val future=original+original.last().copy(timestampMs=1200,normalizedAngles=ArmAngles(null,null,null,null),landmarks=emptyList())
        for (issue in CurlLearnedIssue.values()) assertEquals(extract(original,issue),extract(future,issue))
    }
}
