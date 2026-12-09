package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class CurlCoachPhoneRegressionTest {
    @Test fun perIssueQualityRestoresSupportedElbowCuesWithoutRegressingNormalOrShortReturns() {
        val fixture = javaClass.classLoader!!.getResourceAsStream("curl_coach_phone_regression.json")!!
            .bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        for (element in fixture.getAsJsonArray("clips")) {
            val clip = element.asJsonObject
            val name = clip["name"].asString
            val g = clip.getAsJsonObject("geometry")
            val geometry = FrameGeometry(g["source_width"].asInt, g["source_height"].asInt,
                g["source_rotation_degrees"].asInt, g["processed_width"].asInt, g["processed_height"].asInt)
            val session = CurlCoachSession(ActiveArm.RIGHT, name, 0, emptyMap(), CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW)
            val liveCorrections = mutableListOf<Int>()
            for (frameElement in clip.getAsJsonArray("frames")) {
                val frame = frameElement.asJsonArray
                val time = frame[0].asLong
                val points = frame[2].asJsonArray.mapIndexedNotNull { index, value ->
                    if (value.isJsonNull) null else {
                        val coordinates = value.asJsonArray
                        fun n(i: Int) = coordinates[i].takeUnless { it.isJsonNull }?.asDouble
                        LandmarkSample(ActiveArm.RIGHT.joints[index], n(0), n(1), null, n(2), n(3))
                    }
                }
                val step = session.append(ArmObservation(time, time * 1_000_000, frame[1].asLong, geometry, points,
                    ArmGeometry.angles(points), ArmGeometry.angles(points, geometry.processedWidth.toDouble(), geometry.processedHeight.toDouble())))
                liveCorrections += step.finalized.filter { it.assessment.correction != null }.map { it.returned.cycleId }
            }
            val record = session.finish("manual_finish", clip["finished_elapsed_ms"].asLong)
            assertEquals(name, clip["expected_counts"].asInt, record.detectedReps)
            val extension = record.reps.map { it.assessment.incompleteExtension.state }
            val movement = record.reps.map { it.assessment.elbowMovement.state }
            when (name) {
                "normal_first", "normal_latest" -> {
                    assertEquals(List(7) { CurlIssueState.NOT_OBSERVED } + CurlIssueState.UNKNOWN, extension)
                    assertEquals(extension, movement)
                    assertTrue(liveCorrections.isEmpty())
                }
                "incomplete_extension" -> {
                    assertEquals(List(5) { CurlIssueState.PRESENT }, extension)
                    assertEquals(List(5) { CurlIssueState.NOT_OBSERVED }, movement)
                    assertEquals(listOf(1, 2, 3, 4), liveCorrections)
                }
                "elbow_movement" -> {
                    assertEquals(List(5) { CurlIssueState.UNKNOWN }, extension)
                    // Finish v2 accepts this fresh, locally stable final hold
                    // (independent EMA span 2.856813 degrees, age 93 ms). Wrist
                    // quality still excludes extension; no extra live cue occurs.
                    assertEquals(listOf(CurlIssueState.PRESENT, CurlIssueState.UNKNOWN, CurlIssueState.PRESENT,
                        CurlIssueState.UNKNOWN, CurlIssueState.PRESENT), movement)
                    assertEquals(ReturnAssessmentStatus.RESOLVED, record.reps.last().returned.status)
                    assertEquals("explicit_set_end_with_stable_return", record.reps.last().returned.reason)
                    assertEquals(listOf(1, 3), liveCorrections)
                    assertEquals(1, record.observations.count { it.status == CurlCycleObservationStatus.INTERRUPTED })
                    for (rep in record.reps.filter { it.assessment.elbowMovement.state == CurlIssueState.PRESENT })
                        assertEquals("Keep your upper arm steady by your side.", rep.assessment.correction)
                }
                else -> fail("Unexpected fixture $name")
            }
            println("PHONE_DEVELOPMENT_REPLAY $name count=${record.detectedReps} extension=$extension movement=$movement live_corrections=$liveCorrections")
        }
    }
}
