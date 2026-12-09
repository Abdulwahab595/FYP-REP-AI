package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class ArmCheckCoreTest {
    private fun point(id: Int, x: Double = 0.5, y: Double = 0.5, visibility: Double? = 0.99) =
        LandmarkSample(id, x, y, 0.0, visibility, 0.99)

    private fun visible(side: ActiveArm) = side.joints.map { point(it) }
    private fun angles(side: ActiveArm, moving: Double?, other: Double? = 170.0) =
        if (side == ActiveArm.LEFT) ArmAngles(moving, other, 10.0, 20.0)
        else ArmAngles(other, moving, 10.0, 20.0)

    // Plausible independent elbow motion at 12 Hz. Include initial extension
    // and return holds, and exercise the original detector rather than a mock.
    private fun trace(reps: Int): List<Double> = buildList {
        repeat(12) { add(170.0) }
        repeat(reps) {
            addAll((165 downTo 55 step 5).map { it.toDouble() })
            repeat(3) { add(55.0) }
            addAll((60..170 step 5).map { it.toDouble() })
            repeat(10) { add(170.0) }
        }
    }

    private fun observation(time: Long, side: ActiveArm, angle: Double?, points: List<LandmarkSample> = visible(side)) =
        ArmObservation(time, time * 1_000_000, time + 20, FrameGeometry(640, 480, 90, 480, 640),
            points, angles(side, angle), angles(side, angle))

    @Test fun eightLeftArmRepsAreCountedWithRightArmStill() {
        val counter = SelectedArmCounter(ActiveArm.LEFT)
        var completions = 0
        trace(8).forEachIndexed { i, angle -> if (counter.advance(i * 83L, angles(ActiveArm.LEFT, angle)).completed) completions++ }
        assertEquals(8, counter.total)
        assertEquals(8, completions)
        assertFalse(counter.isActive())
    }

    @Test fun eightRightArmRepsAreCountedWithLeftArmStill() {
        val counter = SelectedArmCounter(ActiveArm.RIGHT)
        trace(8).forEachIndexed { i, angle -> counter.advance(i * 83L, angles(ActiveArm.RIGHT, angle)) }
        assertEquals(8, counter.total)
    }

    @Test fun MovingOnlyTheUnselectedArmDoesNotCount() {
        for (side in ActiveArm.values()) {
            val counter = SelectedArmCounter(side)
            trace(8).forEachIndexed { i, angle -> counter.advance(i * 83L, angles(side, 170.0, angle)) }
            assertEquals(side.wireName, 0, counter.total)
        }
    }

    @Test fun unavailableOppositeArmDoesNotBlockCounting() {
        val counter = SelectedArmCounter(ActiveArm.RIGHT)
        trace(2).forEachIndexed { i, angle -> counter.advance(i * 83L, angles(ActiveArm.RIGHT, angle, null)) }
        assertEquals(2, counter.total)
    }

    @Test fun stoppingDuringARepDoesNotInventACompletion() {
        val session = ArmCheckSession(ActiveArm.LEFT, "test", 100, emptyMap())
        val partial = List(12) { 170.0 } + (165 downTo 65 step 5).map { it.toDouble() }
        partial.forEachIndexed { i, angle -> session.append(observation(i * 83L, ActiveArm.LEFT, angle)) }
        val record = session.finish("manual_finish")
        assertEquals(0, record.detectedReps)
        assertTrue(record.unfinishedCycleAtEnd)
        assertSame(record, session.finish("app_closed"))
        assertEquals("manual_finish", record.endReason)
    }

    @Test fun missingTrackingDiscardsPartialButPreservesCompletedReps() {
        val counter = SelectedArmCounter(ActiveArm.LEFT)
        var time = 0L
        fun feed(angle: Double, issue: String? = null): CounterStep {
            time += 83
            return counter.advance(time, angles(ActiveArm.LEFT, angle), issue)
        }
        trace(1).forEach { feed(it) }
        (165 downTo 60 step 5).forEach { feed(it.toDouble()) }
        assertTrue(counter.isActive())
        val lost = feed(60.0, "selected_arm_visibility_low")
        assertFalse(lost.active)
        assertEquals(1, lost.total)
        (65..170 step 5).forEach { feed(it.toDouble()) }
        repeat(12) { feed(170.0) }
        assertEquals(1, counter.total)
        trace(1).forEach { feed(it) }
        assertEquals(2, counter.total)
    }

    @Test fun longTimeGapCannotCompleteAnInterruptedRep() {
        val counter = SelectedArmCounter(ActiveArm.RIGHT)
        var time = 0L
        (List(12) { 170.0 } + (165 downTo 60 step 5).map { it.toDouble() }).forEach {
            counter.advance(time, angles(ActiveArm.RIGHT, it)); time += 83
        }
        assertTrue(counter.isActive())
        time += 1000
        val firstAfterGap = counter.advance(time, angles(ActiveArm.RIGHT, 60.0))
        assertFalse(firstAfterGap.active)
        (65..170 step 5).forEach { time += 83; counter.advance(time, angles(ActiveArm.RIGHT, it.toDouble())) }
        repeat(12) { time += 83; counter.advance(time, angles(ActiveArm.RIGHT, 170.0)) }
        assertEquals(0, counter.total)
    }

    @Test fun duplicateAndBackwardTimestampsDoNotAdvanceState() {
        val counter = SelectedArmCounter(ActiveArm.LEFT)
        counter.advance(1000, angles(ActiveArm.LEFT, 170.0))
        for (time in listOf(1000L, 999L)) {
            val step = counter.advance(time, angles(ActiveArm.LEFT, 60.0))
            assertEquals("non_increasing_timestamp", step.qualityIssue)
            assertFalse(step.completed)
        }
        assertEquals(0, counter.total)
    }

    @Test fun invalidActiveAnglesNeverCount() {
        for (invalid in listOf(null, Double.NaN, Double.POSITIVE_INFINITY, -1.0, 181.0)) {
            val result = SelectedArmCounter(ActiveArm.LEFT).advance(1, angles(ActiveArm.LEFT, invalid))
            assertEquals("invalid_selected_angle", result.qualityIssue)
            assertEquals(0, result.total)
        }
    }

    @Test fun pixelGeometryCorrectsTheAspectRatio() {
        val points = listOf(point(11, 0.75, 1.0), point(13, 0.5, 0.5), point(15, 0.75, 0.0))
        val scaled = ArmGeometry.angles(points, 200.0, 100.0)
        assertEquals(90.0, scaled.leftElbow!!, 1e-8)
        assertEquals(126.86989764584402, ArmGeometry.angles(points).leftElbow!!, 1e-8)
        assertNull(scaled.rightElbow)
    }

    @Test fun degenerateOrMissingJointsProduceNullAngles() {
        assertNull(ArmGeometry.angles(visible(ActiveArm.LEFT)).leftElbow)
        assertNull(ArmGeometry.angles(emptyList()).leftElbow)
        assertNull(ArmGeometry.angles(visible(ActiveArm.RIGHT), 0.0, 100.0).rightElbow)
    }

    @Test fun qualityUsesOnlyTheSelectedArm() {
        val left = visible(ActiveArm.LEFT)
        assertNull(ArmGeometry.qualityIssue(left, ActiveArm.LEFT))
        assertEquals("selected_arm_not_visible", ArmGeometry.qualityIssue(left, ActiveArm.RIGHT))
        val lowVisibility = left.map { if (it.index == 15) it.copy(visibility = 0.1) else it }
        assertEquals("selected_arm_visibility_low", ArmGeometry.qualityIssue(lowVisibility, ActiveArm.LEFT))
        assertEquals("selected_arm_out_of_frame", ArmGeometry.qualityIssue(left.map { it.copy(x = -0.01) }, ActiveArm.LEFT))
        assertEquals("selected_arm_presence_low", ArmGeometry.qualityIssue(left.map { it.copy(presence = 0.1) }, ActiveArm.LEFT))
    }

    @Test fun missingPosesAreRetainedAsDiagnosticFrames() {
        val session = ArmCheckSession(ActiveArm.RIGHT, "missing", 100, emptyMap())
        val step = session.append(observation(83, ActiveArm.RIGHT, null, emptyList()))
        assertEquals("selected_arm_not_visible", step.qualityIssue)
        val record = session.finish("manual_finish")
        assertEquals(1, record.frames.size)
        assertEquals(0, record.detectedReps)
        assertTrue(record.frames.single().observation.landmarks.isEmpty())
    }

    @Test fun rightArmSelectionPreservesPhysicalLeftAndRightObservations() {
        val session = ArmCheckSession(ActiveArm.RIGHT, "sides", 100, emptyMap())
        val frame = observation(83, ActiveArm.RIGHT, 55.0)
        session.append(frame)
        val record = session.finish("manual_finish")
        assertEquals("right", record.activeArm)
        assertSame(frame, record.frames.single().observation)
        assertEquals(170.0, record.frames.single().observation.pixelScaledAngles.leftElbow!!, 0.0)
        assertEquals(55.0, record.frames.single().observation.pixelScaledAngles.rightElbow!!, 0.0)
    }

    @Test fun jsonPersistsExplicitSideTimingAndMissingDataUnderNonEnglishLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val session = ArmCheckSession(ActiveArm.LEFT, "json", 100, mapOf("camera" to "rear"))
            session.append(observation(83, ActiveArm.LEFT, 123.5))
            session.append(observation(166, ActiveArm.LEFT, null, emptyList()))
            val json = JsonParser.parseString(ArmCheckJson.encode(session.finish("manual_finish"))).asJsonObject
            assertEquals("arm-check-v1", json["schema_version"].asString)
            assertEquals("left", json["active_arm"].asString)
            assertEquals("normal_test_unverified", json["intended_label"].asString)
            val frames = json["frames"].asJsonArray
            val first = frames[0].asJsonObject["observation"].asJsonObject
            assertEquals(83L, first["timestamp_ms"].asLong)
            assertEquals(83_000_000L, first["source_image_timestamp_ns"].asLong)
            assertEquals(123.5, first["pixel_scaled_angles"].asJsonObject["left_elbow"].asDouble, 0.0)
            val missing = frames[1].asJsonObject["observation"].asJsonObject
            assertTrue(missing["pixel_scaled_angles"].asJsonObject["left_elbow"].isJsonNull)
            assertEquals(0, missing["landmarks"].asJsonArray.size())
        } finally { Locale.setDefault(original) }
    }

    @Test fun recordingBoundsAreEnforcedAndFinishedSessionsCannotChange() {
        val session = ArmCheckSession(ActiveArm.LEFT, "bounded", 0, emptyMap())
        repeat(2200) { session.append(observation(it * 83L, ActiveArm.LEFT, null, emptyList())) }
        assertThrows(IllegalStateException::class.java) { session.append(observation(2200 * 83L, ActiveArm.LEFT, null)) }
        val record = session.finish("frame_limit")
        assertThrows(IllegalStateException::class.java) { session.append(observation(2201 * 83L, ActiveArm.LEFT, null)) }
        assertEquals(2200, record.frames.size)
    }
}
