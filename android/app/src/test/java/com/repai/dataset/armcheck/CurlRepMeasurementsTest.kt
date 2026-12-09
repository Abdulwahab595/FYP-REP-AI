package com.repai.dataset.armcheck

import org.junit.Assert.*
import org.junit.Test

class CurlRepMeasurementsTest {
    private fun point(id: Int, x: Double, y: Double) = LandmarkSample(id, x, y, 0.0, 0.99, 0.99)

    private fun points(side: ActiveArm): List<LandmarkSample> = side.joints.let {
        listOf(point(it[0], 0.4, 0.2), point(it[1], 0.5, 0.4), point(it[2], 0.6, 0.3), point(it[3], 0.4, 0.7))
    }

    private fun observation(
        time: Long,
        side: ActiveArm = ActiveArm.LEFT,
        elbow: Double? = 100.0,
        shoulder: Double? = 30.0,
        other: Double? = null,
        landmarks: List<LandmarkSample> = points(side)
    ): ArmObservation {
        val angles = if (side == ActiveArm.LEFT) ArmAngles(elbow, other, shoulder, other)
        else ArmAngles(other, elbow, other, shoulder)
        return ArmObservation(time, time * 1_000_000, time + 20, FrameGeometry(200, 100, 0, 200, 100),
            landmarks, ArmAngles(1.0, 2.0, 3.0, 4.0), angles)
    }

    private fun accumulator(side: ActiveArm = ActiveArm.LEFT, gap: Long = 200) =
        CurlRepMeasurements(side, gap).also { it.start() }

    @Test fun eachPhysicalSideHasIndependentExtremaAndRobustRangeWithoutAnOppositeArm() {
        for (side in ActiveArm.values()) {
            val measurements = accumulator(side)
            val input = listOf(0.0) + (50..130 step 10).map { it.toDouble() } + 180.0
            input.forEachIndexed { index, angle ->
                measurements.append(observation(index * 100L, side, angle, 10.0 + index))
            }
            val result = measurements.finish(completed = true)
            assertEquals(side, result.side)
            assertTrue(result.hasCompleteObservations)
            assertEquals(1000L, result.durationMs)
            val range = result.elbowDegrees!!
            assertEquals(11, range.sampleCount)
            assertEquals(0.0, range.minimum, 0.0)
            assertEquals(180.0, range.maximum, 0.0)
            assertEquals(180.0, range.range, 0.0)
            assertEquals(50.0, range.p10, 0.0)
            assertEquals(130.0, range.p90, 0.0)
            assertEquals(80.0, range.robustRange, 0.0)
            assertEquals(10.0, result.shoulderDegrees!!.range, 0.0)
            val raw = result.samples.last().observation
            assertEquals(180.0, side.elbow(raw.pixelScaledAngles)!!, 0.0)
            assertNull(if (side == ActiveArm.LEFT) raw.pixelScaledAngles.rightElbow else raw.pixelScaledAngles.leftElbow)
            assertEquals(ArmAngles(1.0, 2.0, 3.0, 4.0), raw.normalizedAngles)
        }
    }

    @Test fun oppositeArmMovementCannotChangeSelectedMeasurements() {
        for (side in ActiveArm.values()) {
            val measurements = accumulator(side)
            listOf(10.0, 170.0, 60.0).forEachIndexed { index, other ->
                measurements.append(observation(index * 100L, side, other = other))
            }
            val result = measurements.finish(true)
            assertEquals(0.0, result.elbowDegrees!!.range, 0.0)
            assertEquals(0.0, result.shoulderDegrees!!.range, 0.0)
        }
    }

    @Test fun wholeBodyTranslationDoesNotBecomeElbowTravelButRelativeMovementDoes() {
        val measurements = accumulator()
        val first = measurements.append(observation(0)).torsoRelativeElbow!!
        val translated = points(ActiveArm.LEFT).map { it.copy(x = it.x!! + 0.1, y = it.y!! + 0.05) }
        val second = measurements.append(observation(100, landmarks = translated)).torsoRelativeElbow!!
        // Pixel aspect ratio matters: a normalized x offset of .1 is 20 px, torso length is 50 px.
        assertEquals(0.4, first.alongTorso, 1e-12)
        assertEquals(0.4, first.perpendicularToTorso, 1e-12)
        assertEquals(first.alongTorso, second.alongTorso, 1e-12)
        assertEquals(first.perpendicularToTorso, second.perpendicularToTorso, 1e-12)
        val translatedResult = measurements.finish(true)
        assertEquals(0.0, translatedResult.elbowAlongTorso!!.range, 1e-12)
        assertEquals(0.0, translatedResult.elbowPerpendicularToTorso!!.range, 1e-12)

        measurements.start()
        measurements.append(observation(0, landmarks = translated))
        val movedElbow = translated.map { if (it.index == 13) it.copy(x = it.x!! + 0.1) else it }
        measurements.append(observation(100, landmarks = movedElbow))
        assertEquals(0.4, measurements.finish(true).elbowPerpendicularToTorso!!.range, 1e-12)
    }

    @Test fun torsoCoordinatesAreInvariantToCommonImageScaleAndInPlaneRotation() {
        val measurements = accumulator()
        val original = measurements.append(observation(0)).torsoRelativeElbow!!
        // Rotate the pixel-coordinate offsets by 90 degrees and scale by 0.5.
        val transformed = points(ActiveArm.LEFT).map {
            val pixelX = (it.x!! - 0.4) * 200.0
            val pixelY = (it.y!! - 0.2) * 100.0
            it.copy(x = 0.5 - pixelY * 0.5 / 200.0, y = 0.5 + pixelX * 0.5 / 100.0)
        }
        val after = measurements.append(observation(100, landmarks = transformed)).torsoRelativeElbow!!
        assertEquals(original.alongTorso, after.alongTorso, 1e-12)
        assertEquals(original.perpendicularToTorso, after.perpendicularToTorso, 1e-12)
    }

    @Test fun emptyAndPartialCyclesAreExplicitlyInsufficient() {
        val measurements = accumulator()
        val empty = measurements.finish(true)
        assertFalse(empty.hasCompleteObservations)
        assertTrue(MeasurementInsufficiency.EMPTY_CYCLE in empty.insufficiencies)
        assertNull(empty.durationMs)
        assertNull(empty.elbowDegrees)
        assertNull(empty.trackingQualityFraction)
        assertNull(empty.usableMeasurementFraction)

        measurements.start()
        measurements.append(observation(100))
        measurements.append(observation(200))
        val partial = measurements.finish(false)
        assertEquals(setOf(MeasurementInsufficiency.PARTIAL_CYCLE), partial.insufficiencies)
        assertFalse(partial.hasCompleteObservations)
        assertEquals(100L, partial.durationMs)
    }

    @Test fun trackingLossIsRetainedAndExcludedFromStatisticsWithoutATunedQualityCutoff() {
        val measurements = accumulator()
        for (index in 0..5) {
            val lost = index in listOf(1, 2, 4)
            val landmarks = points(ActiveArm.LEFT).map { if (lost) it.copy(visibility = 0.1) else it }
            measurements.append(observation(index * 100L, elbow = if (lost) 0.0 else 100.0, landmarks = landmarks))
        }
        val result = measurements.finish(true)
        assertEquals(6, result.samples.size)
        assertEquals(3, result.lostTrackingSamples)
        assertEquals(2, result.longestLostTrackingRun)
        assertEquals(0.5, result.trackingQualityFraction!!, 0.0)
        assertEquals(0.5, result.usableMeasurementFraction!!, 0.0)
        val elbow = result.elbowDegrees!!
        assertEquals(3, elbow.sampleCount)
        assertEquals(100.0, elbow.minimum, 0.0)
        assertEquals(0.0, result.samples[1].observation.pixelScaledAngles.leftElbow!!, 0.0)
        assertTrue(MeasurementInsufficiency.TRACKING_LOSS in result.insufficiencies)
        assertFalse(result.hasCompleteObservations)
    }

    @Test fun invalidAnglesRemainRawButCannotPolluteRanges() {
        val measurements = accumulator()
        val invalids = listOf(null, Double.NaN, Double.POSITIVE_INFINITY, -1.0, 181.0)
        invalids.forEachIndexed { index, value -> measurements.append(observation(index * 100L, elbow = value, shoulder = value)) }
        measurements.append(observation(500, elbow = 50.0))
        measurements.append(observation(600, elbow = 100.0))
        val result = measurements.finish(true)
        assertEquals(7, result.samples.size)
        assertTrue(result.samples[1].observation.pixelScaledAngles.leftElbow!!.isNaN())
        val elbow = result.elbowDegrees!!
        assertEquals(2, elbow.sampleCount)
        assertEquals(50.0, elbow.minimum, 0.0)
        assertEquals(100.0, elbow.maximum, 0.0)
        assertEquals(55.0, elbow.p10, 1e-12)
        assertEquals(95.0, elbow.p90, 1e-12)
        assertTrue(MeasurementInsufficiency.INVALID_ANGLES in result.insufficiencies)
        assertFalse(result.hasCompleteObservations)
    }

    @Test fun missingOrDegenerateGeometryIsNullAndNeverInventedFromTheOppositeSide() {
        val base = observation(0)
        val degenerate = base.landmarks.map { if (it.index == 23) it.copy(x = 0.4, y = 0.2) else it }
        val variants = listOf(
            base.copy(landmarks = degenerate),
            base.copy(geometry = base.geometry.copy(processedWidth = 0)),
            base.copy(landmarks = points(ActiveArm.RIGHT)),
            base.copy(landmarks = emptyList())
        )
        for (variant in variants) {
            val measurements = accumulator()
            measurements.append(variant)
            val result = measurements.finish(true)
            assertNull(result.samples.single().torsoRelativeElbow)
            assertNull(result.elbowAlongTorso)
            assertNull(result.elbowPerpendicularToTorso)
            assertEquals(0.0, result.usableMeasurementFraction!!, 0.0)
            assertTrue(MeasurementInsufficiency.UNAVAILABLE_TORSO_GEOMETRY in result.insufficiencies)
            assertFalse(result.hasCompleteObservations)
        }
    }

    @Test fun eachStatisticReportsItsOwnCoverageWhenOnlySomeMeasurementsAreAvailable() {
        val measurements = accumulator()
        measurements.append(observation(0, elbow = null, shoulder = 30.0))
        measurements.append(observation(100, elbow = 100.0, shoulder = null))
        val validAngles = observation(200, elbow = 120.0, shoulder = 40.0)
        measurements.append(validAngles.copy(geometry = validAngles.geometry.copy(processedHeight = 0)))
        val result = measurements.finish(true)
        val elbow = result.elbowDegrees!!
        val shoulder = result.shoulderDegrees!!
        assertEquals(2, elbow.sampleCount)
        assertEquals(100.0, elbow.minimum, 0.0)
        assertEquals(120.0, elbow.maximum, 0.0)
        assertEquals(2, shoulder.sampleCount)
        assertEquals(30.0, shoulder.minimum, 0.0)
        assertEquals(40.0, shoulder.maximum, 0.0)
        assertEquals(2, result.elbowAlongTorso!!.sampleCount)
        assertEquals(2, result.elbowPerpendicularToTorso!!.sampleCount)
        assertEquals(1.0, result.trackingQualityFraction!!, 0.0)
        assertEquals(0.0, result.usableMeasurementFraction!!, 0.0)
        assertFalse(result.hasCompleteObservations)
    }

    @Test fun duplicateBackwardAndNegativeTimesDoNotMoveTheAcceptedClockOrRanges() {
        val measurements = accumulator()
        listOf(-1L, 100L, 150L, 150L, 120L, 900L).forEachIndexed { index, time ->
            measurements.append(observation(time, elbow = if (index in listOf(0, 3, 4)) 0.0 else 100.0))
        }
        val result = measurements.finish(true)
        assertNull(result.durationMs)
        assertEquals(3, result.samples.count { it.timestampIssue != null })
        val elbow = result.elbowDegrees!!
        assertEquals(3, elbow.sampleCount)
        assertEquals(100.0, elbow.minimum, 0.0)
        assertEquals(1, result.gapCount)
        assertEquals(750L, result.largestGapMs)
        assertEquals(750L, result.samples.last().precedingGapMs)
        assertTrue(MeasurementInsufficiency.INVALID_TIMESTAMPS in result.insufficiencies)
        assertTrue(MeasurementInsufficiency.TIMESTAMP_GAP in result.insufficiencies)
    }

    @Test fun validTimestampGapRetainsElapsedTimeWithoutInventingMissingSamples() {
        val measurements = accumulator(gap = 200)
        measurements.append(observation(100))
        measurements.append(observation(300))
        measurements.append(observation(501))
        val result = measurements.finish(true)
        assertEquals(401L, result.durationMs)
        assertEquals(1, result.gapCount)
        assertEquals(201L, result.largestGapMs)
        assertEquals(3, result.samples.size)
        assertEquals(1.0, result.trackingQualityFraction!!, 0.0)
        assertFalse(result.hasCompleteObservations)
    }

    @Test fun finishingResetsClockAndAllMeasurementsAndLifecyclePreventsSilentReplacement() {
        val measurements = CurlRepMeasurements(ActiveArm.LEFT, 200, maximumSamples = 2)
        assertThrows(IllegalStateException::class.java) { measurements.append(observation(0)) }
        assertThrows(IllegalStateException::class.java) { measurements.finish(false) }
        measurements.start()
        measurements.append(observation(1000, elbow = 0.0))
        assertThrows(IllegalStateException::class.java) { measurements.start() }
        measurements.append(observation(1100, elbow = 180.0), "capture_tracking_lost")
        assertThrows(IllegalStateException::class.java) { measurements.append(observation(1200)) }
        val first = measurements.finish(false)
        assertEquals("capture_tracking_lost", first.samples.last().trackingIssue)
        assertThrows(IllegalStateException::class.java) { measurements.finish(false) }
        measurements.start()
        measurements.append(observation(0, elbow = 70.0))
        measurements.append(observation(100, elbow = 80.0))
        val second = measurements.finish(true)
        assertTrue(second.hasCompleteObservations)
        assertEquals(100L, second.durationMs)
        assertEquals(70.0, second.elbowDegrees!!.minimum, 0.0)
        assertEquals(0, second.lostTrackingSamples)
        assertEquals(0, second.gapCount)
        assertEquals(2, first.samples.size)
        assertEquals(1000L, first.samples.first().observation.timestampMs)
    }

    @Test fun retainedRawLandmarksAreSnapshottedAgainstCallerListMutation() {
        val landmarks = points(ActiveArm.LEFT).toMutableList()
        val measurements = accumulator()
        measurements.append(observation(0, landmarks = landmarks))
        landmarks.clear()
        assertEquals(4, measurements.finish(false).samples.single().observation.landmarks.size)
    }
}
