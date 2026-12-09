package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class CurlDemoTest {
    @Test fun replayActualPhoneRecordingsPreservesEveryCounterUpdate() {
        val input = javaClass.getResourceAsStream("/curl_phone_replay.json") ?: error("Missing replay fixture")
        val sessions = input.bufferedReader().use { JsonParser.parseReader(it).asJsonArray }
        assertEquals(4, sessions.size())
        for (entry in sessions) {
            val session = entry.asJsonObject
            val side = ActiveArm.valueOf(session["side"].asString.uppercase())
            val counter = SelectedArmCounter(side)
            for (frame in session["frames"].asJsonArray) {
                val f = frame.asJsonObject
                val a = f["angles"].asJsonArray
                val issue = if (f["issue"].isJsonNull) null else f["issue"].asString
                val result = counter.advance(f["time"].asLong,
                    ArmAngles(a[0].asDouble, a[1].asDouble, a[2].asDouble, a[3].asDouble), issue)
                val where = "${session["id"].asString} at ${f["time"]}"
                assertEquals(where, f["count"].asInt, result.total)
                assertEquals(where, f["completed"].asBoolean, result.completed)
                assertEquals(where, f["active"].asBoolean, result.active)
                if (f["smooth"].isJsonNull) assertNull(result.smoothedElbow)
                else assertEquals(where, f["smooth"].asDouble, result.smoothedElbow!!, 1e-8)
            }
            assertEquals(session["final_count"].asInt, counter.total)
        }
    }

    @Test fun wrongArmGuidanceKeepsExplicitSelection() {
        val text = CurlDemoPresentation.guidance(ActiveArm.RIGHT, "selected_arm_visibility_low", true, true, false)
        assertTrue(text.contains("Right arm unclear"))
        assertTrue(text.contains("Check your arm selection"))
        assertFalse(text.contains("Form"))
    }

    @Test fun missingPoseGuidanceAndInitialPositionRemainDistinct() {
        assertTrue(CurlDemoPresentation.guidance(ActiveArm.LEFT, "selected_arm_not_visible", false, true, false).contains("Show your left"))
        assertTrue(CurlDemoPresentation.guidance(ActiveArm.LEFT, null, false, true, false).contains("Hold your working arm down"))
        assertTrue(CurlDemoPresentation.guidance(ActiveArm.LEFT, null, false, true, true).contains("Tracking your left arm"))
    }

    private fun record(frames: List<DiagnosticFrame>, reason: String = "manual_finish") =
        ArmCheckRecord(sessionId = "test", activeArm = "right", startedAtEpochMs = 0,
            device = emptyMap(), endReason = reason, detectedReps = 0, unfinishedCycleAtEnd = false, frames = frames)

    private fun frame(time: Long, issue: String? = null) = DiagnosticFrame(
        ArmObservation(time, time * 1_000_000, time, FrameGeometry(640, 480, 90, 480, 640),
            emptyList(), ArmAngles(null, null, null, null), ArmAngles(null, null, null, null)),
        CounterStep(0, false, false, null, issue))

    @Test fun summaryDoesNotCallZeroSampleSetWellTracked() {
        val text = CurlDemoPresentation.summary(record(emptyList()))
        assertTrue(text.contains("0 / 8 reps detected"))
        assertTrue(text.contains("No tracking samples"))
        assertFalse(text.contains("stayed visible"))
    }

    @Test fun summaryReportsTrackingLossAndGapsWithoutFormScore() {
        for (frames in listOf(listOf(frame(0), frame(83, "selected_arm_visibility_low")), listOf(frame(0), frame(700)))) {
            val text = CurlDemoPresentation.summary(record(frames))
            assertTrue(text.contains("Tracking was interrupted"))
            assertTrue(text.contains("Form assessment is not included"))
        }
    }

    @Test fun summaryDistinguishesAutomaticCompletionFromEarlyStop() {
        val base = record(listOf(frame(1000), frame(1083)))
        val complete = CurlDemoPresentation.summary(base.copy(detectedReps = 8, endReason = "eight_detected_reps"))
        assertTrue(complete.contains("Eight-rep target reached"))
        assertTrue(complete.contains("Working arm stayed visible"))
        val early = CurlDemoPresentation.summary(base.copy(detectedReps = 3))
        assertTrue(early.contains("3 / 8 reps detected"))
        assertTrue(early.contains("Set ended manually"))
        assertFalse(early.contains("target reached"))
    }

    @Test fun timeDisplaysMinutesWithoutNegativeValues() {
        assertEquals("00:00", CurlDemoPresentation.time(-1))
        assertEquals("00:43", CurlDemoPresentation.time(43_900))
        assertEquals("03:00", CurlDemoPresentation.time(180_000))
    }
}
