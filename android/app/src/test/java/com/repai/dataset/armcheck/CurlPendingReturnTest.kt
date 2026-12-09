package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class CurlPendingReturnTest {
    private class Trace(initial: Double = 170.0) {
        val frames = mutableListOf(0L to initial)
        fun move(milliseconds: Int, angle: Double): Trace {
            val (start, before) = frames.last()
            require(milliseconds % 100 == 0)
            for (delta in 100..milliseconds step 100) frames.add(start + delta to (before + (angle - before) * delta / milliseconds))
            return this
        }
        fun hold(milliseconds: Int) = move(milliseconds, frames.last().second)
        fun curl(returnAngle: Double = 170.0, holdMs: Int = 900) = move(1000, 45.0).hold(200).move(1000, returnAngle).hold(holdMs)
    }
    private fun feed(component: CurlPendingReturn, trace: Trace): List<CurlReturnAssessment> =
        trace.frames.flatMap { component.advance(it.first, it.second).finalized }

    @Test fun realClipsPreserveEightObservationsAndResolveThePausedReturnLater() {
        val fixture = javaClass.classLoader!!.getResourceAsStream("curl_development_return_replay.json")!!
            .bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        for (clipElement in fixture.getAsJsonArray("clips")) {
            val clip = clipElement.asJsonObject
            val component = CurlPendingReturn()
            val results = mutableListOf<CurlReturnAssessment>()
            val frames = clip.getAsJsonArray("frames")
            for (element in frames) {
                val frame = element.asJsonArray
                results += component.advance(frame[0].asLong, frame[1].asDouble,
                    if (frame[2].isJsonNull) null else frame[2].asString).finalized
            }
            results += component.finish(frames.last().asJsonArray[0].asLong, CurlSetEnd.EXPLICIT_SET_END).finalized
            assertEquals(clip["name"].asString, clip["expected_cycles"].asInt, component.observedCompletedCycles)
            assertEquals((1..8).toList(), results.map { it.cycleId })
            if (clip["name"].asString.contains("IncompleteRange")) {
                val paused = results.single { it.cycleId == 4 }
                assertEquals(ReturnAssessmentStatus.RESOLVED, paused.status)
                assertEquals("next_flexion", paused.reason)
                assertEquals(21899L, paused.observedCycle.endMs)
                assertTrue(paused.observedCycle.endExtensionDegrees!! < 120.0)
                assertTrue(paused.returnAngleDegrees!! > 130.0)
                val returnTimestamp = paused.returnTimestampMs!!
                assertTrue(returnTimestamp >= 22999L)
                assertTrue(paused.finalizedAtMs > returnTimestamp)
            }
        }
    }

    @Test fun aLongPauseDoesNotPublishThenContinuedLoweringRevisesTheReturn() {
        val component = CurlPendingReturn()
        val trace = Trace().hold(800).curl(125.0, 2000)
        assertTrue(feed(component, trace).isEmpty())
        assertTrue(component.hasPendingReturn)
        assertEquals(1, component.observedCompletedCycles)
        val previousSize = trace.frames.size
        trace.move(1000, 170.0).hold(800).move(1000, 45.0)
        val results = trace.frames.drop(previousSize).flatMap { component.advance(it.first, it.second).finalized }
        assertEquals(1, results.size)
        assertEquals(ReturnAssessmentStatus.RESOLVED, results.single().status)
        assertTrue(results.single().returnAngleDegrees!! > 165.0)
        assertEquals(1, component.observedCompletedCycles)
        // The next unfinished curl cannot acquire a completion from Stop.
        assertTrue(component.finish(trace.frames.last().first, CurlSetEnd.EXPLICIT_SET_END).finalized.isEmpty())
    }

    @Test fun explicitSetEndCanResolveAFreshStableLastReturnExactlyOnce() {
        val component = CurlPendingReturn()
        val trace = Trace().hold(800).curl()
        assertTrue(feed(component, trace).isEmpty())
        val result = component.finish(trace.frames.last().first, CurlSetEnd.EXPLICIT_SET_END).finalized.single()
        assertEquals(ReturnAssessmentStatus.RESOLVED, result.status)
        assertEquals("explicit_set_end_with_stable_return", result.reason)
        assertTrue(result.returnAngleDegrees!! > 165.0)
        assertEquals(1, component.observedCompletedCycles)
        assertTrue(component.finish(trace.frames.last().first, CurlSetEnd.EXPLICIT_SET_END).finalized.isEmpty())
    }

    @Test fun automaticOrInterruptedStopCannotCertifyTheLastReturn() {
        for (end in listOf(CurlSetEnd.AUTOMATIC_STOP, CurlSetEnd.INTERRUPTED)) {
            val component = CurlPendingReturn()
            val trace = Trace().hold(800).curl()
            feed(component, trace)
            val result = component.finish(trace.frames.last().first, end).finalized.single()
            assertEquals(ReturnAssessmentStatus.UNKNOWN, result.status)
            assertNull(result.returnAngleDegrees)
            assertEquals(1, component.observedCompletedCycles)
        }
    }

    @Test fun explicitFinishAcceptsLocalStabilityAfterSmallSettledDriftWithoutChangingThePeak() {
        for (drift in listOf(3.25, 4.5, 5.75)) {
            val component = CurlPendingReturn()
            val trace = Trace().hold(800).curl()
            assertTrue(feed(component, trace).isEmpty())
            val before = trace.frames.size
            trace.move(500, 170.0 - drift).hold(1000)
            assertTrue(trace.frames.drop(before).flatMap { component.advance(it.first, it.second).finalized }.isEmpty())
            val now = trace.frames.last().first
            assertEquals(CurlFinishState.READY, component.finishState(now))
            // Reading readiness, even after waiting, never resolves or adds a rep.
            repeat(3) { assertEquals(CurlFinishState.READY, component.finishState(now + 100)) }
            assertTrue(component.hasPendingReturn)
            assertEquals(1, component.observedCompletedCycles)
            val result = component.finish(now + 100, CurlSetEnd.EXPLICIT_SET_END).finalized.single()
            assertEquals(ReturnAssessmentStatus.RESOLVED, result.status)
            assertTrue(result.returnAngleDegrees!! > 169.0)
            assertTrue(result.returnTimestampMs!! < now - 1000)
            assertEquals(CurlFinishState.FINISHED, component.finishState(now + 100))
        }
    }

    @Test fun aLocallySteadyButNotYetConfirmedNewBendIsNotFinishReady() {
        val component = CurlPendingReturn(CurlCycleObserverConfig(endpointStableMs = 200, directionConfirmationMs = 300))
        val trace = Trace().hold(800).curl()
        feed(component, trace)
        assertEquals(1, component.observedCompletedCycles)
        assertTrue(component.hasPendingReturn)
        val before = trace.frames.last().first
        assertTrue(component.advance(before + 100, 162.0).finalized.isEmpty())
        assertTrue(component.advance(before + 200, 162.0).finalized.isEmpty())
        assertTrue(component.advance(before + 300, 162.0).finalized.isEmpty())
        assertEquals(CurlFinishState.SETTLE_RETURN, component.finishState(before + 300))
        val result = component.finish(before + 300, CurlSetEnd.EXPLICIT_SET_END).finalized.single()
        assertEquals(ReturnAssessmentStatus.UNKNOWN, result.status)
    }

    @Test fun readinessDoesNotFreezeAProvisionalReturnOrBridgeMissingEvidence() {
        val component = CurlPendingReturn()
        assertEquals(CurlFinishState.TRACKING_UNAVAILABLE, component.finishState(0))
        val trace = Trace().hold(800)
        feed(component, trace)
        assertEquals(CurlFinishState.NO_PENDING_RETURN, component.finishState(800))
        val before = trace.frames.size
        trace.curl(125.0)
        trace.frames.drop(before).forEach { component.advance(it.first, it.second) }
        val pause = trace.frames.last().first
        assertEquals(CurlFinishState.READY, component.finishState(pause))
        assertEquals(CurlFinishState.TRACKING_UNAVAILABLE, component.finishState(pause + 501))
        // Readiness must not consume the return or advance its evidence clock.
        val afterPause = trace.frames.size
        trace.move(1000, 170.0).hold(800)
        val steps = trace.frames.drop(afterPause).map { component.advance(it.first, it.second) }
        assertTrue(steps.all { it.finalized.isEmpty() })
        val returned = component.finish(trace.frames.last().first, CurlSetEnd.EXPLICIT_SET_END).finalized.single()
        assertTrue(returned.returnAngleDegrees!! > 169.0)
        assertTrue(returned.returnTimestampMs!! > pause)
    }

    @Test fun savedPhoneEndingsKeepCountsAndOnlyTheStablePendingEndBecomesResolved() {
        val fixture = javaClass.classLoader!!.getResourceAsStream("curl_finish_phone_replay.json")!!
            .bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        assertEquals(10, fixture.getAsJsonArray("sessions").size())
        for (element in fixture.getAsJsonArray("sessions")) {
            val clip = element.asJsonObject
            val component = CurlPendingReturn()
            val results = mutableListOf<CurlReturnAssessment>()
            for (frameElement in clip.getAsJsonArray("frames")) {
                val frame = frameElement.asJsonArray
                results += component.advance(frame[0].asLong, if (frame[1].isJsonNull) null else frame[1].asDouble,
                    if (frame[2].isJsonNull) null else frame[2].asString).finalized
            }
            val id = clip["session_id"].asString
            val now = clip["finished_at_model_timestamp_ms"].asLong
            val ready = component.finishState(now)
            if (id.contains("1791307819944")) assertEquals(CurlFinishState.READY, ready)
            if (id.contains("1791272769468")) assertEquals(CurlFinishState.SETTLE_RETURN, ready)
            results += component.finish(now, CurlSetEnd.EXPLICIT_SET_END).finalized
            val count = clip["recorded_count"].asInt
            assertEquals(id, count, component.observedCompletedCycles)
            assertEquals(id, (1..count).toList(), results.map { it.cycleId })
            assertEquals(id, clip["expected_unresolved_cycle_ids"].asJsonArray.map { it.asInt },
                results.filter { it.status == ReturnAssessmentStatus.UNKNOWN }.map { it.cycleId })
        }
    }

    @Test fun stopDuringFirstUnfinishedMovementInventsNeitherAssessmentNorRep() {
        val component = CurlPendingReturn()
        val trace = Trace().hold(800).move(1000, 45.0)
        assertTrue(feed(component, trace).isEmpty())
        assertEquals(CurlFinishState.UNFINISHED_MOVEMENT, component.finishState(trace.frames.last().first))
        val step = component.finish(trace.frames.last().first, CurlSetEnd.EXPLICIT_SET_END)
        assertEquals(0, component.observedCompletedCycles)
        assertTrue(step.finalized.isEmpty())
        assertEquals(CurlCycleObservationStatus.INCOMPLETE, step.observedCycle!!.status)
    }

    @Test fun stopWhileContinuingToLowerKeepsReturnUnknown() {
        val component = CurlPendingReturn()
        val trace = Trace().hold(800).curl(120.0).move(300, 150.0)
        assertTrue(feed(component, trace).isEmpty())
        assertEquals(CurlFinishState.SETTLE_RETURN, component.finishState(trace.frames.last().first))
        val result = component.finish(trace.frames.last().first, CurlSetEnd.EXPLICIT_SET_END).finalized.single()
        assertEquals(ReturnAssessmentStatus.UNKNOWN, result.status)
        assertEquals("return_not_settled", result.reason)
    }

    @Test fun staleFramesCannotCertifyExplicitSetEnd() {
        val component = CurlPendingReturn()
        val trace = Trace().hold(800).curl()
        feed(component, trace)
        val result = component.finish(trace.frames.last().first + 501, CurlSetEnd.EXPLICIT_SET_END).finalized.single()
        assertEquals(ReturnAssessmentStatus.UNKNOWN, result.status)
        assertEquals("stale_or_missing_return", result.reason)
    }

    @Test fun badTrackingInvalidViewAndGapsInvalidatePendingReturnWithoutBridging() {
        for (issue in listOf("selected_arm_visibility_low", "view_invalid", "invalid_selected_angle", "sample_gap")) {
            val component = CurlPendingReturn()
            val trace = Trace().hold(800).curl(125.0)
            feed(component, trace)
            val time = trace.frames.last().first + if (issue == "sample_gap") 600L else 100L
            val step = component.advance(time, if (issue == "invalid_selected_angle") null else 125.0,
                if (issue == "view_invalid" || issue == "selected_arm_visibility_low") issue else null)
            val result = step.finalized.single()
            assertEquals(ReturnAssessmentStatus.UNKNOWN, result.status)
            assertEquals(issue, result.reason)
            assertFalse(component.hasPendingReturn)
            repeat(10) { assertTrue(component.advance(time + (it + 1) * 100, 170.0).finalized.isEmpty()) }
            assertTrue(component.finish(time + 1000, CurlSetEnd.EXPLICIT_SET_END).finalized.isEmpty())
            assertEquals(1, component.observedCompletedCycles)
        }
    }

    @Test fun duplicateAndBackwardFramesDoNotChangeAssessmentOrTimers() {
        val trace = Trace().hold(800).curl(125.0).move(1000, 170.0).hold(800).curl()
        fun run(duplicates: Boolean): List<CurlReturnAssessment> {
            val component = CurlPendingReturn()
            val results = mutableListOf<CurlReturnAssessment>()
            trace.frames.forEach { (time, angle) ->
                results += component.advance(time, angle).finalized
                if (duplicates) {
                    assertTrue(component.advance(time, 0.0, "view_invalid").finalized.isEmpty())
                    assertTrue(component.advance(time - 1, 180.0).finalized.isEmpty())
                }
            }
            return results + component.finish(trace.frames.last().first, CurlSetEnd.EXPLICIT_SET_END).finalized
        }
        assertEquals(run(false), run(true))
    }

    @Test fun continuousCurlsResolveOnReversalWithoutDuplicateAssessments() {
        val component = CurlPendingReturn()
        val trace = Trace().hold(800).curl(140.0, 0).curl(140.0)
        val results = feed(component, trace) + component.finish(trace.frames.last().first, CurlSetEnd.EXPLICIT_SET_END).finalized
        assertEquals(2, component.observedCompletedCycles)
        assertEquals(listOf(1, 2), results.map { it.cycleId })
        assertTrue(results.all { it.status == ReturnAssessmentStatus.RESOLVED })
        assertEquals("next_flexion", results.first().reason)
    }
}
