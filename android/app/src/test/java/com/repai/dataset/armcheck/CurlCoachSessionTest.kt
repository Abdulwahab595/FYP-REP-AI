package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class CurlCoachSessionTest {
    private data class Clip(val name: String, val expectedCycles: Int, val observations: List<ArmObservation>)

    private fun clips(): List<Clip> {
        val fixture = javaClass.classLoader!!.getResourceAsStream("curl_development_return_replay.json")!!
            .bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        return fixture.getAsJsonArray("clips").map { element ->
            val clip = element.asJsonObject
            val width = clip["processed_width"].asInt
            val height = clip["processed_height"].asInt
            val observations = clip.getAsJsonArray("frames").map { frameElement ->
                val frame = frameElement.asJsonArray
                val time = frame[0].asLong
                val points = frame[3].asJsonArray.mapIndexed { index, pointElement ->
                    val point = pointElement.asJsonArray
                    LandmarkSample(ActiveArm.RIGHT.joints[index], point[0].asDouble, point[1].asDouble,
                        null, point[2].asDouble, point[3].asDouble)
                }
                ArmObservation(time, time * 1_000_000, time,
                    FrameGeometry(width, height, 0, width, height), points,
                    ArmGeometry.angles(points), ArmGeometry.angles(points, width.toDouble(), height.toDouble()))
            }
            Clip(clip["name"].asString, clip["expected_cycles"].asInt, observations)
        }
    }

    private fun session(id: String = "set-a", side: ActiveArm = ActiveArm.RIGHT,
                        setup: CurlCoachSetup = CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW) =
        CurlCoachSession(side, id, 1_800_000_000_000L, mapOf("model" to "test-device"), setup)

    private fun replay(clip: Clip, setup: CurlCoachSetup = CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW): CurlCoachRecord {
        val session = session(clip.name, setup = setup)
        clip.observations.forEach(session::append)
        return session.finish("manual_finish", clip.observations.last().receivedElapsedRealtimeMs)
    }

    // Generate physical right-arm landmarks, so session routing and geometry are
    // exercised instead of injecting detector events or completed assessments.
    private class Trace {
        val samples = mutableListOf(0L to 170.0)
        fun move(milliseconds: Int, angle: Double): Trace {
            val (start, before) = samples.last()
            require(milliseconds % 100 == 0)
            for (delta in 100..milliseconds step 100)
                samples += start + delta to before + (angle - before) * delta / milliseconds
            return this
        }
        fun hold(milliseconds: Int) = move(milliseconds, samples.last().second)
        fun curl() = move(1000, 45.0).hold(200).move(1000, 170.0).hold(900)
        fun observations(modelOrigin: Long = 0, receiptOrigin: Long = 0): List<ArmObservation> = samples.map { (time, angle) ->
            val radians = Math.toRadians(angle)
            fun point(index: Int, x: Double, y: Double) = LandmarkSample(index, x / 360, y / 640, null, .99, .99)
            val points = listOf(point(12, 144.0, 160.0), point(14, 144.0, 270.0),
                point(16, 144.0 + 110 * sin(radians), 270.0 - 110 * cos(radians)), point(24, 144.0, 416.0))
            val timestamp = time + modelOrigin
            ArmObservation(timestamp, timestamp * 1_000_000, time + receiptOrigin,
                FrameGeometry(360, 640, 0, 360, 640), points,
                ArmGeometry.angles(points), ArmGeometry.angles(points, 360.0, 640.0))
        }
    }

    private fun assertUnknown(rep: CurlCoachRep) {
        assertEquals(CurlIssueState.UNKNOWN, rep.assessment.incompleteExtension.state)
        assertEquals(CurlIssueState.UNKNOWN, rep.assessment.elbowMovement.state)
        assertNull(rep.assessment.correction)
    }

    @Test fun realClipSessionsKeepEightObservationsAndOneOutcomePerRep() {
        val fixtures = clips()
        assertEquals(3, fixtures.size)
        for (clip in fixtures) {
            val record = replay(clip)
            assertEquals(clip.name, 8, clip.expectedCycles)
            assertEquals(clip.name, clip.expectedCycles, record.detectedReps)
            assertEquals((1..8).toList(), record.reps.map { it.returned.cycleId })
            assertEquals(clip.observations.size, record.frames.size)
            assertEquals(8, record.observations.count { it.status == CurlCycleObservationStatus.COMPLETED })
            for (rep in record.reps) {
                assertEquals(record.sessionId, rep.sessionId)
                assertEquals("right", rep.activeArm)
                rep.returned.returnTimestampMs?.let { end ->
                    val measured = rep.measurements!!
                    assertEquals(ActiveArm.RIGHT, measured.side)
                    assertEquals(rep.returned.observedCycle.startMs, measured.samples.first().observation.timestampMs)
                    assertEquals(end, measured.samples.last().observation.timestampMs)
                    assertEquals(end - rep.returned.observedCycle.startMs, measured.durationMs)
                }
            }
            // Conditional rule exercise only: the setup declaration is not view validation.
            if (clip.name.contains("IncompleteRange"))
                assertTrue(record.reps.any { it.assessment.incompleteExtension.state == CurlIssueState.PRESENT })
            if (clip.name.contains("ElbowMoving"))
                assertTrue(record.reps.any { it.assessment.elbowMovement.state == CurlIssueState.PRESENT })
        }
    }

    @Test fun pausedFourthRangeReturnIncludesLaterLoweringInItsMeasurementWindow() {
        val clip = clips().single { it.name.contains("IncompleteRange") }
        val record = replay(clip)
        val rep = record.reps.single { it.returned.cycleId == 4 }
        val returned = rep.returned
        val measured = rep.measurements!!
        val returnTimestamp = returned.returnTimestampMs!!
        assertEquals(ReturnAssessmentStatus.RESOLVED, returned.status)
        assertEquals("next_flexion", returned.reason)
        assertEquals(21899L, returned.observedCycle.endMs)
        assertTrue(returnTimestamp >= 22999L)
        assertTrue(returnTimestamp > returned.observedCycle.endMs)
        assertTrue(returned.returnAngleDegrees!! > 130.0)
        assertEquals(returnTimestamp, measured.samples.last().observation.timestampMs)
        assertEquals(clip.observations.filter {
            it.timestampMs in returned.observedCycle.startMs..returnTimestamp
        }.map { it.timestampMs }, measured.samples.map { it.observation.timestampMs })
        assertNotEquals("measurement_window_mismatch", rep.assessment.incompleteExtension.reason)

        val review = checkNotNull(CurlMovementReview.from(record))
        val repReplay = review.reps.single { it.number == 4 }
        val pose = checkNotNull(repReplay.clip)
        assertEquals(rep.assessment.incompleteExtension.state, repReplay.straightening)
        assertEquals(rep.assessment.elbowMovement.state, repReplay.upperArm)
        assertEquals(rep.assessment.correction, repReplay.correction)
        assertEquals(measured.durationMs, pose.durationMs)
        assertEquals(0L, pose.frames.first().timeMs)
        assertEquals(pose.durationMs, pose.frames.last().timeMs)
        assertEquals(measured.samples.last().observation.landmarks.first().x,
            pose.frames.last().points.first().x)

        val origin = record.frames.first().observation.timestampMs
        val metadata = CurlVideoInfo("recording.mp4", origin, returnTimestamp,
            pose.width, pose.height, record.frames.size)
        val videoReview = checkNotNull(CurlMovementReview.from(record.copy(video = metadata)))
        assertEquals("recording.mp4", videoReview.videoFileName)
        assertEquals(returned.observedCycle.startMs - origin,
            videoReview.reps.single { it.number == 4 }.clip?.videoStartMs)
        val truncated = metadata.copy(lastModelTimestampMs = returned.observedCycle.endMs)
        assertNull(checkNotNull(CurlMovementReview.from(record.copy(video = truncated)))
            .reps.single { it.number == 4 }.clip?.videoStartMs)
    }

    @Test fun replayPreservesTheSelectedLeftArmAndHidesMissingFrames() {
        val session = session(side = ActiveArm.LEFT)
        val samples = Trace().hold(900).curl().observations().map { original ->
            val points = original.landmarks.map { it.copy(index = it.index - 1) }
            val geometry = original.geometry
            original.copy(landmarks = points, normalizedAngles = ArmGeometry.angles(points),
                pixelScaledAngles = ArmGeometry.angles(points,
                    geometry.processedWidth.toDouble(), geometry.processedHeight.toDouble()))
        }
        samples.forEach(session::append)
        val record = session.finish("manual_finish", samples.last().receivedElapsedRealtimeMs)
        val review = checkNotNull(CurlMovementReview.from(record))
        assertEquals("left", review.arm)
        assertEquals(1, review.initialRep)
        val pose = checkNotNull(review.reps.single().clip)
        assertEquals(ActiveArm.LEFT.joints, pose.frames.first().points.map { it.index })
        assertNull(CurlMovementReview.from(record.copy(frames = emptyList())))
    }

    @Test fun countOnlySessionsKeepCountsButEveryFormOutcomeIsUnknown() {
        for (clip in clips()) {
            val record = replay(clip, CurlCoachSetup.COUNT_ONLY)
            assertEquals(8, record.detectedReps)
            assertEquals(8, record.reps.size)
            record.reps.forEach { rep ->
                assertUnknown(rep)
                assertEquals("view_not_verified", rep.assessment.incompleteExtension.reason)
            }
            assertTrue(CurlCoachPresentation.summary(record).contains("Form coaching was off"))
        }
    }

    @Test fun videoFailureExportRetainsTheNativeErrorAndCaptureStage() {
        val failure = CurlVideoFailure("fill_yuv_planes", "test.encoder", 480, 640, 0, 0,
            "java.nio.BufferOverflowException", "Plane is too small", null,
            listOf("CurlSetVideo.fillImage"), listOf(mapOf("row_stride" to 512, "pixel_stride" to 2)))
        val record = session().finish("manual_finish", 0).copy(
            videoIssue = "video_recording_failed_pose_data_saved", videoFailure = failure)
        val json = JsonParser.parseString(CurlCoachJson.encode(record)).asJsonObject
        assertTrue(json["video"].isJsonNull)
        val detail = json.getAsJsonObject("video_failure")
        assertEquals("fill_yuv_planes", detail["stage"].asString)
        assertEquals("test.encoder", detail["encoder"].asString)
        assertEquals("java.nio.BufferOverflowException", detail["exception_type"].asString)
        assertEquals(512, detail.getAsJsonArray("input_planes")[0].asJsonObject["row_stride"].asInt)
    }

    @Test fun reopeningSavedSetKeepsVideoTimesCountsAndFinalDecisions() {
        val original = replay(clips().first()).copy(sessionId = "coach_saved_video",
            video = CurlVideoInfo("coach_saved_video.mp4", 0L, 120000L, 480, 640, 195))
        val decoded = CurlCoachJson.decode(CurlCoachJson.encode(original))
        assertEquals(original, decoded)
        assertEquals(CurlSetReview.from(original), CurlSetReview.from(decoded))
        assertEquals(CurlMovementReview.from(original), CurlMovementReview.from(decoded))

        val legacy = JsonParser.parseString(CurlCoachJson.encode(original)).asJsonObject
        legacy.remove("video")
        legacy.remove("video_issue")
        legacy.remove("video_failure")
        val withoutVideo = CurlCoachJson.decode(legacy.toString())
        assertNull(withoutVideo.video)
        assertEquals(original.reps, withoutVideo.reps)
        assertNotNull(CurlMovementReview.from(withoutVideo))
    }

    @Test fun savedSetLookupSkipsBrokenOrMismatchedFilesAndFindsLatestFinalizedSet() {
        val directory = java.nio.file.Files.createTempDirectory("curl-saved-sets").toFile()
        try {
            val original = replay(clips().first()).copy(sessionId = "coach_valid")
            java.io.File(directory, "coach_valid.json").apply {
                writeText(CurlCoachJson.encode(original)); setLastModified(1000)
            }
            java.io.File(directory, "coach_broken.json").apply {
                writeText("{broken"); setLastModified(2000)
            }
            java.io.File(directory, "coach_mismatch.json").apply {
                writeText(CurlCoachJson.encode(original)); setLastModified(3000)
            }
            java.io.File(directory, "coach_incomplete.json").apply {
                writeText(CurlCoachJson.encode(original.copy(sessionId = "coach_incomplete", reps = emptyList())))
                setLastModified(4000)
            }
            assertEquals(original, CurlSavedSets.latest(directory))
        } finally {
            directory.listFiles()?.forEach { it.delete() }
            directory.delete()
        }
    }

    @Test fun physicalArmRoutingAndNewSessionDoNotShareCountsOrAssessments() {
        val clip = clips().first()
        val right = session("right-set")
        val left = session("left-set", ActiveArm.LEFT)
        clip.observations.forEach { observation ->
            right.append(observation)
            left.append(observation)
        }
        val receipt = clip.observations.last().receivedElapsedRealtimeMs
        val rightRecord = right.finish("manual_finish", receipt)
        val leftRecord = left.finish("manual_finish", receipt)
        assertEquals(8, rightRecord.detectedReps)
        assertTrue(rightRecord.reps.all { it.sessionId == "right-set" && it.activeArm == "right" })
        assertEquals(0, leftRecord.detectedReps)
        assertTrue(leftRecord.reps.isEmpty())
        assertTrue(leftRecord.frames.all { it.qualityIssue == "selected_arm_not_visible" })
        assertEquals("left-set", leftRecord.sessionId)
        assertEquals("left", leftRecord.activeArm)

        val next = session("next-right-set")
        val partial = Trace().hold(800).move(1000, 45.0).observations()
        partial.forEach(next::append)
        val nextRecord = next.finish("manual_finish", partial.last().receivedElapsedRealtimeMs)
        assertEquals(0, nextRecord.detectedReps)
        assertTrue(nextRecord.reps.isEmpty())
        assertEquals("next-right-set", nextRecord.sessionId)
        assertEquals(8, rightRecord.reps.size)
    }

    @Test fun finishUsesCurrentElapsedDelayAndOnlyFreshExplicitStopResolvesLastReturn() {
        data class EndCase(val reason: String, val delay: Long, val returnReason: String, val resolved: Boolean)
        val cases = listOf(
            EndCase("manual_finish", 100, "explicit_set_end_with_stable_return", true),
            EndCase("manual_finish", 501, "stale_or_missing_return", false),
            EndCase("time_limit", 0, "automatic_stop_unresolved", false),
            EndCase("frame_limit", 0, "automatic_stop_unresolved", false),
            EndCase("lifecycle_stop", 0, "interrupted", false)
        )
        val observations = Trace().hold(800).curl().observations(modelOrigin = 50_000, receiptOrigin = 1_000_000)
        for (case in cases) {
            val session = session()
            observations.forEach(session::append)
            assertEquals(1, session.repCount)
            val last = observations.last()
            val record = session.finish(case.reason, last.receivedElapsedRealtimeMs + case.delay)
            val rep = record.reps.single()
            assertEquals(last.timestampMs + case.delay, record.finishedAtModelTimestampMs)
            assertEquals(case.returnReason, rep.returned.reason)
            assertEquals(if (case.resolved) ReturnAssessmentStatus.RESOLVED else ReturnAssessmentStatus.UNKNOWN,
                rep.returned.status)
            if (!case.resolved) {
                assertNull(rep.returned.returnTimestampMs)
                assertNull(rep.measurements)
                assertUnknown(rep)
            }
            assertSame(record, session.finish("manual_finish", last.receivedElapsedRealtimeMs + 10_000))
            assertThrows(IllegalStateException::class.java) { session.append(last) }
        }
    }

    @Test fun stoppingAnUnfinishedMovementNeverAddsARepOrAssessment() {
        for (completedFirst in listOf(false, true)) {
            val trace = Trace().hold(800)
            if (completedFirst) trace.curl()
            trace.move(1000, 45.0)
            val observations = trace.observations()
            val session = session()
            observations.forEach(session::append)
            val expected = if (completedFirst) 1 else 0
            assertEquals(expected, session.repCount)
            val record = session.finish("manual_finish", observations.last().receivedElapsedRealtimeMs)
            assertEquals(expected, record.detectedReps)
            assertEquals(expected, record.reps.size)
            assertTrue(record.unfinishedCycleAtEnd)
            assertEquals(CurlCycleObservationStatus.INCOMPLETE, record.observations.last().status)
        }
    }

    @Test fun liveReadinessUsesCurrentReceiptDelayAndCannotAuthorizeAStaleFinish() {
        val session = session()
        val observations = Trace().hold(800).curl().observations(modelOrigin = 50000, receiptOrigin = 1000000)
        observations.forEach(session::append)
        val last = observations.last()
        assertEquals(CurlFinishState.READY, session.finishState(last.receivedElapsedRealtimeMs + 100))
        assertEquals(CurlFinishState.TRACKING_UNAVAILABLE, session.finishState(last.receivedElapsedRealtimeMs + 501))
        val record = session.finish("manual_finish", last.receivedElapsedRealtimeMs + 501)
        assertEquals(ReturnAssessmentStatus.UNKNOWN, record.reps.single().returned.status)
        assertEquals("explicit-finish-local-stability-v2", record.returnAssessmentVersion)
        assertEquals(1, record.detectedReps)
    }

    @Test fun eighthCountKeepsCaptureOpenUntilReturnCanResolveAndNinthRepCanBeObserved() {
        val trace = Trace().hold(800)
        repeat(8) { trace.curl() }
        val session = session()
        val initial = trace.observations()
        val steps = initial.map(session::append)
        assertEquals(8, session.repCount)
        assertTrue(steps.last().pendingReturn)
        assertEquals((1..7).toList(), steps.flatMap { it.finalized }.map { it.returned.cycleId })

        trace.curl()
        val continued = trace.observations().drop(initial.size).map(session::append)
        assertEquals(9, session.repCount)
        val eighth = continued.flatMap { it.finalized }.single()
        assertEquals(8, eighth.returned.cycleId)
        assertEquals(ReturnAssessmentStatus.RESOLVED, eighth.returned.status)
        assertEquals("next_flexion", eighth.returned.reason)
        val record = session.finish("manual_finish", trace.observations().last().receivedElapsedRealtimeMs)
        assertEquals(8, record.targetReps)
        assertEquals(9, record.detectedReps)
        assertEquals((1..9).toList(), record.reps.map { it.returned.cycleId })
        assertEquals(trace.samples.size, record.frames.size)
    }

    @Test fun exportKeepsConfigurationSetupProvenanceAndRepEvidenceTogether() {
        val config = CurlCycleObserverConfig(maximumFrameGapMs = 400)
        val profile = CurlFormProfile(extensionIssueAtOrBelow = 149.0, minimumDurationMs = 800)
        val session = CurlCoachSession(ActiveArm.RIGHT, "export-set", 123456789,
            mapOf("model" to "test-device"), CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW, config, profile)
        val observations = Trace().hold(800).curl().observations()
        observations.forEach(session::append)
        val record = session.finish("manual_finish", observations.last().receivedElapsedRealtimeMs)
        val json = JsonParser.parseString(CurlCoachJson.encode(record)).asJsonObject
        assertEquals("curl-coach-v1", json["schema_version"].asString)
        assertEquals("export-set", json["session_id"].asString)
        assertEquals("right", json["active_arm"].asString)
        assertEquals(123456789L, json["started_at_epoch_ms"].asLong)
        assertEquals("test-device", json.getAsJsonObject("device")["model"].asString)
        assertEquals("USER_CONFIRMED_SIDE_VIEW", json["setup"].asString)
        assertEquals("user_declaration_only_no_automatic_view_verification", json["view_verification"].asString)
        assertEquals("provisional_rules_not_trained_form_classifier", json["assessment_method"].asString)
        assertEquals("curl_cycle_observer_v1", json["count_method"].asString)
        assertEquals("upright-pixel-angles-v1-not-legacy-compatible", json["feature_version"].asString)
        assertEquals("pose_landmarker_lite.task", json["pose_model"].asString)
        assertEquals("0.10.14", json["pose_library"].asString)
        assertEquals(400L, json.getAsJsonObject("observer_config")["maximum_frame_gap_ms"].asLong)
        assertEquals(149.0, json.getAsJsonObject("form_profile")["extension_issue_at_or_below"].asDouble, 0.0)
        assertEquals(800L, json.getAsJsonObject("form_profile")["minimum_duration_ms"].asLong)
        assertEquals(observations.size, json.getAsJsonArray("frames").size())
        val rep = json.getAsJsonArray("reps").single().asJsonObject
        assertEquals("export-set", rep["session_id"].asString)
        assertEquals("right", rep["active_arm"].asString)
        assertEquals(json["form_profile"], rep.getAsJsonObject("assessment")["profile"])
        assertEquals("RESOLVED", rep.getAsJsonObject("returned")["status"].asString)
        assertEquals(record.reps.single().measurements!!.samples.size,
            rep.getAsJsonObject("measurements").getAsJsonArray("samples").size())
    }
}
