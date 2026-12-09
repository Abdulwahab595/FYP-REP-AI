package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class CurlFormAssessmentTest {
    private val assessor = CurlFormAssessor()
    private val supported = CurlAssessmentView.SUPPORTED_SIDE_VIEW
    private data class Evidence(val returned: CurlReturnAssessment, val measured: CurlCycleMeasurements)

    // Geometrically generated curls: independent elbow flexion and upper-arm travel.
    private fun evidence(extension: Double = 170.0, shoulderTravel: Double = 0.0,
                         visibility: Double = .99, gapAfterPeak: Long = 0): Evidence {
        val samples = (0..12).map { i ->
            val progress = if (i <= 6) i / 6.0 else (12 - i) / 6.0
            val elbowAngle = if (i <= 6) 170.0 + (45.0 - 170.0) * i / 6 else 45.0 + (extension - 45.0) * (i - 6) / 6
            val theta = Math.toRadians(shoulderTravel * progress)
            val phi = Math.toRadians(elbowAngle)
            val sx = 144.0; val sy = 160.0
            val ex = sx + 110 * sin(theta); val ey = sy + 110 * cos(theta)
            val ux = sx - ex; val uy = sy - ey
            val wx = ex + ux * cos(phi) - uy * sin(phi)
            val wy = ey + ux * sin(phi) + uy * cos(phi)
            fun point(id: Int, x: Double, y: Double) = LandmarkSample(id, x / 360, y / 640, null, visibility, .99)
            val points = listOf(point(12, sx, sy), point(14, ex, ey), point(16, wx, wy), point(24, sx, 416.0))
            val time = i * 100L + if (i > 6) gapAfterPeak else 0
            ArmObservation(time, time * 1_000_000, time, FrameGeometry(360, 640, 0, 360, 640), points,
                ArmGeometry.angles(points), ArmGeometry.angles(points, 360.0, 640.0))
        }
        val measurements = CurlRepMeasurements(ActiveArm.RIGHT, 1000)
        measurements.start(); samples.forEach { measurements.append(it) }
        val end = samples.last().timestampMs
        val event = CurlCycleObservation(CurlCycleObservationStatus.COMPLETED, null, 0, 600, end, end,
            170.0, 45.0, extension, 125.0, extension - 45.0, samples.size, 100,
            CurlCycleEndpointEvidence.STABLE_ENDPOINT, CurlCycleEndpointEvidence.STABLE_ENDPOINT)
        return Evidence(CurlReturnAssessment(1, event, ReturnAssessmentStatus.RESOLVED,
            "explicit_set_end_with_stable_return", extension, end, end), measurements.finish(true))
    }
    private fun assess(e: Evidence, view: CurlAssessmentView = supported) =
        assessor.assess(ActiveArm.RIGHT, e.returned, e.measured, view)
    private fun assertUnknown(result: CurlFormResult) {
        assertEquals(CurlIssueState.UNKNOWN, result.incompleteExtension.state)
        assertEquals(CurlIssueState.UNKNOWN, result.elbowMovement.state)
        assertNull(result.correction)
    }

    @Test fun fullReturnAndSteadyUpperArmProduceNoTargetedCorrection() {
        val result = assess(evidence())
        assertEquals(CurlIssueState.NOT_OBSERVED, result.incompleteExtension.state)
        assertEquals(CurlIssueState.NOT_OBSERVED, result.elbowMovement.state)
        assertNull(result.correction)
    }
    @Test fun shortReturnGetsExtensionCueWithoutInventingElbowMovement() {
        val result = assess(evidence(extension = 130.0))
        assertEquals(CurlIssueState.PRESENT, result.incompleteExtension.state)
        assertEquals(CurlIssueState.NOT_OBSERVED, result.elbowMovement.state)
        assertEquals("Lower with control and let your arm straighten further.", result.correction)
    }
    @Test fun movingUpperArmWithFullReturnGetsOnlyMovementCue() {
        val result = assess(evidence(shoulderTravel = 55.0))
        assertEquals(CurlIssueState.NOT_OBSERVED, result.incompleteExtension.state)
        assertEquals(CurlIssueState.PRESENT, result.elbowMovement.state)
        assertEquals("Keep your upper arm steady by your side.", result.correction)
    }
    @Test fun bothErrorsRemainSeparateWithOnePrioritizedCue() {
        val result = assess(evidence(extension = 130.0, shoulderTravel = 55.0))
        assertEquals(CurlIssueState.PRESENT, result.incompleteExtension.state)
        assertEquals(CurlIssueState.PRESENT, result.elbowMovement.state)
        assertEquals("Lower with control and let your arm straighten further.", result.correction)
    }
    @Test fun borderlineExtensionIsUnknownInsteadOfForcedIntoAClass() {
        val result = assess(evidence(extension = 155.0))
        assertEquals(CurlIssueState.UNKNOWN, result.incompleteExtension.state)
        assertEquals(CurlIssueState.NOT_OBSERVED, result.elbowMovement.state)
        assertNull(result.correction)
    }
    @Test fun unverifiedOrUnsuitableViewNeverGetsConfidentFormJudgments() {
        for (view in listOf(CurlAssessmentView.UNVERIFIED, CurlAssessmentView.UNSUITABLE))
            assertUnknown(assess(evidence(130.0, 55.0), view))
        val e = evidence()
        assertUnknown(assessor.assess(ActiveArm.RIGHT, e.returned, e.measured))
    }
    @Test fun unresolvedReturnAndWrongMeasurementWindowRemainUnknown() {
        val e = evidence()
        assertUnknown(assess(e.copy(returned = e.returned.copy(status = ReturnAssessmentStatus.UNKNOWN))))
        val extended = e.returned.copy(returnTimestampMs = 1300, finalizedAtMs = 1400)
        assertEquals("measurement_window_mismatch", assess(e.copy(returned = extended)).incompleteExtension.reason)
        assertUnknown(assess(e.copy(returned = extended)))
    }
    @Test fun trackingThatPassesCountingCanStillBeTooWeakForForm() {
        val e = evidence(visibility = .6)
        assertTrue(e.measured.hasCompleteObservations)
        assertUnknown(assess(e))
        assertEquals("tracking_quality_low", assess(e).incompleteExtension.reason)
    }
    @Test fun gapsCannotBeHiddenByALooserMeasurementPolicy() {
        val e = evidence(gapAfterPeak = 500)
        assertTrue(e.measured.hasCompleteObservations)
        assertUnknown(assess(e))
        assertEquals("measurement_time_gap", assess(e).incompleteExtension.reason)
    }

    @Test fun moderateWristUncertaintyDoesNotEraseStrongUpperArmEvidence() {
        val original = evidence(extension = 130.0, shoulderTravel = 55.0)
        for (weakPresence in listOf(false, true)) {
            val samples = original.measured.samples.map { sample ->
                sample.copy(observation = sample.observation.copy(landmarks = sample.observation.landmarks.map { point ->
                    if (point.index != 16) point else if (weakPresence) point.copy(presence = .7) else point.copy(visibility = .7)
                }))
            }
            val e = original.copy(measured = original.measured.copy(samples = samples))
            val result = assess(e)
            assertEquals(CurlIssueState.UNKNOWN, result.incompleteExtension.state)
            assertEquals(CurlIssueState.PRESENT, result.elbowMovement.state)
            assertEquals("Keep your upper arm steady by your side.", result.correction)
            assertUnknown(assess(e, CurlAssessmentView.UNVERIFIED))
            assertUnknown(assess(e.copy(returned = e.returned.copy(status = ReturnAssessmentStatus.UNKNOWN))))
        }
    }

    @Test fun sharedJointsAndBasicCycleTrackingRemainMandatoryOnEverySample() {
        val original = evidence(130.0, 55.0)
        for (id in listOf(12, 14, 24, 16)) {
            val samples = original.measured.samples.mapIndexed { index, sample ->
                if (index != 6) sample else sample.copy(observation = sample.observation.copy(
                    landmarks = sample.observation.landmarks.map { point ->
                        if (point.index != id) point else point.copy(visibility = if (id == 16) .49 else .79)
                    }))
            }
            assertUnknown(assess(original.copy(measured = original.measured.copy(samples = samples))))
        }
    }
    @Test fun wrongArmAndPartialMeasurementsAreRejected() {
        val e = evidence()
        assertUnknown(assessor.assess(ActiveArm.LEFT, e.returned, e.measured, supported))
        assertUnknown(assess(e.copy(measured = e.measured.copy(completedBoundary = false))))
        assertUnknown(assessor.assess(ActiveArm.RIGHT, e.returned, null, supported))
    }
    @Test fun missingMovementStatisticsDoNotCreateAGlobalCorrectVerdict() {
        val e = evidence()
        val result = assess(e.copy(measured = e.measured.copy(shoulderDegrees = null)))
        assertEquals(CurlIssueState.NOT_OBSERVED, result.incompleteExtension.state)
        assertEquals(CurlIssueState.UNKNOWN, result.elbowMovement.state)
        assertNull(result.correction)
    }
    @Test fun alongTorsoMovementCannotBeCalledSteadyFromPerpendicularCoordinateAlone() {
        val e = evidence()
        val along = MeasurementRange(e.measured.samples.size, 0.0, .5, .1, .4)
        val result = assess(e.copy(measured = e.measured.copy(elbowAlongTorso = along)))
        assertEquals(CurlIssueState.UNKNOWN, result.elbowMovement.state)
    }
    @Test fun conflictingMotionSignalsAndInvalidStatisticsAreUnknown() {
        val e = evidence(shoulderTravel = 55.0)
        val flat = MeasurementRange(e.measured.samples.size, 0.0, 0.0, 0.0, 0.0)
        assertEquals(CurlIssueState.UNKNOWN, assess(e.copy(measured = e.measured.copy(
            elbowAlongTorso = flat, elbowPerpendicularToTorso = flat))).elbowMovement.state)
        assertEquals(CurlIssueState.UNKNOWN, assess(e.copy(measured = e.measured.copy(
            shoulderDegrees = flat.copy(p90 = Double.NaN)))).elbowMovement.state)
    }
    @Test fun invalidReturnAndConfigurationAreRejected() {
        val e = evidence()
        assertUnknown(assess(e.copy(returned = e.returned.copy(returnAngleDegrees = Double.NaN))))
        assertThrows(IllegalArgumentException::class.java) { CurlFormProfile(extensionIssueAtOrBelow = 170.0) }
        assertThrows(IllegalArgumentException::class.java) { CurlFormProfile(elbowSpreadClearAtOrBelow = Double.NaN) }
    }
    @Test fun resultPreservesTheFullConfigurationEvenWhenProfileNameIsReused() {
        val e = evidence(155.0)
        val custom = CurlFormProfile(extensionIssueAtOrBelow = 156.0)
        val result = CurlFormAssessor(custom).assess(ActiveArm.RIGHT, e.returned, e.measured, supported)
        assertEquals(CurlIssueState.PRESENT, result.incompleteExtension.state)
        assertEquals(custom, result.profile)
        assertNotEquals(assessor.profile, result.profile)
    }

    @Test fun developmentClipsExerciseRulesConditionallyAndPreserveViewUncertainty() {
        val fixture = javaClass.classLoader!!.getResourceAsStream("curl_development_return_replay.json")!!
            .bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        for (element in fixture.getAsJsonArray("clips")) {
            val clip = element.asJsonObject
            val width = clip["processed_width"].asInt; val height = clip["processed_height"].asInt
            val observations = clip.getAsJsonArray("frames").map { frameElement ->
                val frame = frameElement.asJsonArray; val time = frame[0].asLong
                val points = frame[3].asJsonArray.mapIndexed { index, pointElement ->
                    val p = pointElement.asJsonArray
                    LandmarkSample(ActiveArm.RIGHT.joints[index], p[0].asDouble, p[1].asDouble, null, p[2].asDouble, p[3].asDouble)
                }
                ArmObservation(time, time * 1_000_000, time, FrameGeometry(width, height, 0, width, height), points,
                    ArmGeometry.angles(points), ArmGeometry.angles(points, width.toDouble(), height.toDouble()))
            }
            val pending = CurlPendingReturn()
            val returns = observations.flatMap { pending.advance(it.timestampMs, it.pixelScaledAngles.rightElbow,
                ArmGeometry.qualityIssue(it.landmarks, ActiveArm.RIGHT)).finalized } +
                pending.finish(observations.last().timestampMs, CurlSetEnd.EXPLICIT_SET_END).finalized
            assertEquals(8, returns.size)
            val cautions = clip.getAsJsonArray("view_caution_cycles").map { it.asInt }
            val conditional = mutableListOf<CurlFormResult>()
            val reviewGated = mutableListOf<CurlFormResult>()
            for (returned in returns) {
                val measurements = returned.returnTimestampMs?.let { end ->
                    val accumulator = CurlRepMeasurements(ActiveArm.RIGHT, 500)
                    accumulator.start()
                    observations.filter { it.timestampMs in returned.observedCycle.startMs..end }.forEach { accumulator.append(it) }
                    accumulator.finish(true)
                }
                // This is an explicit ASSUMPTION for rule exercise, never view validation.
                conditional += assessor.assess(ActiveArm.RIGHT, returned, measurements, supported)
                assertUnknown(assessor.assess(ActiveArm.RIGHT, returned, measurements))
                reviewGated += assessor.assess(ActiveArm.RIGHT, returned, measurements,
                    if (returned.cycleId in cautions) CurlAssessmentView.UNVERIFIED else supported)
            }
            val name = clip["name"].asString
            val extensionHits = conditional.count { it.incompleteExtension.state == CurlIssueState.PRESENT }
            val movementHits = conditional.count { it.elbowMovement.state == CurlIssueState.PRESENT }
            if (name.contains("IncompleteRange")) assertTrue(extensionHits > 0) else assertEquals(0, extensionHits)
            if (name.contains("ElbowMoving")) assertTrue(movementHits > 0) else assertEquals(0, movementHits)
            for (result in reviewGated.filter { it.cycleId in cautions }) assertUnknown(result)
            println("DEVELOPMENT_ONLY $name conditional_extension=$extensionHits conditional_movement=$movementHits " +
                "review_gated_unknown=${reviewGated.count { it.incompleteExtension.state == CurlIssueState.UNKNOWN && it.elbowMovement.state == CurlIssueState.UNKNOWN }}")
        }
    }
}
