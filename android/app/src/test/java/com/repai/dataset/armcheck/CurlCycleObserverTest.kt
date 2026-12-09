package com.repai.dataset.armcheck

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sin

class CurlCycleObserverTest {
    private data class Point(val time: Long, val angle: Double)
    private class Trace(initial: Double) {
        val points = mutableListOf(Point(0, initial))
        fun move(duration: Long, angle: Double): Trace {
            points.add(Point(points.last().time + duration, angle)); return this
        }
        fun hold(duration: Long) = move(duration, points.last().angle)
        fun cycle(bottom: Double, returned: Double, returnHold: Long = 800): Trace =
            move(1000, bottom).hold(200).move(1000, returned).hold(returnHold)
        fun sampled(intervalMs: Long = 83): List<Point> {
            val output = mutableListOf<Point>()
            var segment = 0
            var time = 0L
            while (time <= points.last().time) {
                while (segment < points.lastIndex - 1 && time > points[segment + 1].time) segment++
                val a = points[segment]; val b = points[segment + 1]
                val fraction = (time - a.time).toDouble() / (b.time - a.time)
                output.add(Point(time, a.angle + fraction * (b.angle - a.angle)))
                time += intervalMs
            }
            return output
        }
    }

    private fun replay(trace: Trace, interval: Long = 83): List<CurlCycleObservation> {
        val observer = CurlCycleObserver()
        return trace.sampled(interval).mapNotNull { observer.advance(it.time, it.angle) }
    }
    private fun completed(events: List<CurlCycleObservation>) =
        events.filter { it.status == CurlCycleObservationStatus.COMPLETED }

    @Test fun observesRepeatedFullCyclesWithMeasuredEndpoints() {
        val trace = Trace(170.0).hold(800)
        repeat(3) { trace.cycle(50.0, 170.0) }
        val cycles = completed(replay(trace))
        assertEquals(3, cycles.size)
        cycles.forEach {
            assertTrue(it.startMs < it.flexionPeakMs)
            assertTrue(it.flexionPeakMs < it.endMs)
            assertTrue(it.endMs <= it.confirmedAtMs)
            assertTrue(it.minimumElbowDegrees < 60.0)
            assertTrue(it.endExtensionDegrees!! > 160.0)
            assertTrue(it.flexionTravelDegrees > 100.0)
            assertTrue(it.sampleCount > 10)
            assertTrue(it.maximumSampleGapMs <= 83)
            assertNull(it.reason)
        }
    }

    @Test fun observesIncompleteExtensionPatternsWithoutDemandingReturnToInitialAngle() {
        val trace = Trace(170.0).hold(800)
        repeat(3) { trace.cycle(45.0, 110.0) }
        val cycles = completed(replay(trace))
        assertEquals(3, cycles.size)
        assertTrue(cycles.first().startExtensionDegrees > 160.0)
        assertTrue(cycles.first().endExtensionDegrees!! < 120.0)
        assertTrue(cycles.drop(1).all { it.startExtensionDegrees < 120.0 })
        assertTrue(cycles.all { it.endExtensionDegrees!! < 120.0 })
    }

    @Test fun observesCyclesEntirelyBelowTheLegacyArmingAngle() {
        val trace = Trace(115.0).hold(800)
        repeat(3) { trace.cycle(45.0, 115.0) }
        val cycles = completed(replay(trace))
        // The third endpoint crosses the old stability window's tolerance near
        // rollover. Retaining its already-stable suffix must preserve that cycle.
        assertEquals(3, cycles.size)
        assertTrue(cycles.all { it.startExtensionDegrees < 140.0 && it.endExtensionDegrees!! < 140.0 })
    }

    @Test fun endpointEvidenceRequiresThreeDistinctSamplesAsWellAsElapsedDuration() {
        val movement = Trace(115.0).hold(400).cycle(45.0, 115.0).sampled().filter { it.time >= 483 }
        fun run(initialTimes: List<Long>): List<CurlCycleObservation> {
            val observer = CurlCycleObserver()
            val events = mutableListOf<CurlCycleObservation>()
            initialTimes.forEach { observer.advance(it, 115.0)?.let(events::add) }
            movement.forEach { observer.advance(it.time, it.angle)?.let(events::add) }
            return completed(events)
        }
        assertTrue(run(listOf(0, 400)).isEmpty())
        assertTrue(run(listOf(0, 400, 400)).isEmpty())
        assertEquals(1, run(listOf(0, 200, 400)).size)
    }

    @Test fun observesReducedFlexionSeparatelyFromReducedExtension() {
        val flexionLimited = completed(replay(Trace(170.0).hold(800).cycle(110.0, 170.0))).single()
        val extensionLimited = completed(replay(Trace(110.0).hold(800).cycle(50.0, 110.0))).single()
        assertTrue(flexionLimited.minimumElbowDegrees > 100.0)
        assertTrue(flexionLimited.endExtensionDegrees!! > 160.0)
        assertTrue(extensionLimited.minimumElbowDegrees < 60.0)
        assertTrue(extensionLimited.endExtensionDegrees!! < 120.0)
        // Similar travel does not imply the same endpoint pattern or a form label.
        assertEquals(flexionLimited.flexionTravelDegrees, extensionLimited.flexionTravelDegrees, 3.0)
    }

    @Test fun continuousCyclesCloseOnSustainedReversalWithoutDoubleReporting() {
        val trace = Trace(130.0).hold(800)
            .cycle(45.0, 130.0, 0)
            .cycle(45.0, 130.0, 0)
            .cycle(45.0, 130.0, 900)
        val cycles = completed(replay(trace))
        assertEquals(3, cycles.size)
        assertEquals(CurlCycleEndpointEvidence.SUSTAINED_REVERSAL, cycles.first().endEvidence)
        assertEquals(CurlCycleEndpointEvidence.STABLE_ENDPOINT, cycles.last().endEvidence)
        assertTrue(cycles.zipWithNext().all { (a, b) -> b.startMs >= a.endMs })
    }

    @Test fun skipsInitialDescendingFragmentButObservesTheNextWholeCycle() {
        val trace = Trace(110.0).move(600, 45.0).hold(150).move(1000, 160.0)
            .hold(800).cycle(45.0, 160.0)
        val cycles = completed(replay(trace))
        assertEquals(1, cycles.size)
        assertTrue(cycles.single().startMs >= 1750)
    }

    @Test fun observedExtensionReversalCanAnchorWithoutAnInitialHold() {
        val trace = Trace(45.0).move(1000, 150.0).move(1000, 45.0)
            .hold(200).move(1000, 150.0).hold(800)
        val cycles = completed(replay(trace))
        assertEquals(1, cycles.size)
        assertEquals(CurlCycleEndpointEvidence.SUSTAINED_REVERSAL, cycles.single().startEvidence)
    }

    @Test fun holdsJitterAndIsolatedSpikesCannotBecomeCycles() {
        val observer = CurlCycleObserver()
        val events = mutableListOf<CurlCycleObservation>()
        repeat(180) { index ->
            val angle = if (index == 70) 30.0 else 130.0 + sin(index.toDouble())
            observer.advance(index * 83L, angle)?.let { events.add(it) }
        }
        assertTrue(completed(events).isEmpty())
        assertNull(observer.finish())
    }

    @Test fun trackingLossDiscardsActiveMovementAndRecoveryDoesNotBridgeIt() {
        val trace = Trace(160.0).hold(800).cycle(45.0, 160.0)
            .cycle(45.0, 160.0)
        val observer = CurlCycleObserver()
        val events = mutableListOf<CurlCycleObservation>()
        trace.sampled().forEach {
            observer.advance(it.time, it.angle,
                if (it.time in 1500L..1750L) "selected_arm_visibility_low" else null)?.let(events::add)
        }
        assertEquals(1, completed(events).size)
        val interrupted = events.single { it.status == CurlCycleObservationStatus.INTERRUPTED }
        assertEquals("selected_arm_visibility_low", interrupted.reason)
        assertEquals(CurlCycleEndpointEvidence.NOT_CONFIRMED, interrupted.endEvidence)
    }

    @Test fun longGapCannotBridgeTheTwoHalvesOfAMovement() {
        val observer = CurlCycleObserver()
        val events = mutableListOf<CurlCycleObservation>()
        val trace = Trace(160.0).hold(800).cycle(45.0, 160.0)
            .cycle(45.0, 160.0)
        trace.sampled().filterNot { it.time in 1450L..2250L }.forEach {
            observer.advance(it.time, it.angle)?.let(events::add)
        }
        assertEquals(1, completed(events).size)
        assertEquals("sample_gap", events.single { it.status == CurlCycleObservationStatus.INTERRUPTED }.reason)
    }

    @Test fun stopDuringFlexionOrUnfinishedExtensionNeverCompletesACycle() {
        for (trace in listOf(
            Trace(160.0).hold(800).move(1000, 45.0).hold(200),
            Trace(160.0).hold(800).move(1000, 45.0).hold(200).move(180, 65.0)
        )) {
            val observer = CurlCycleObserver()
            assertTrue(completed(trace.sampled().mapNotNull { observer.advance(it.time, it.angle) }).isEmpty())
            val stopped = observer.finish()!!
            assertEquals(CurlCycleObservationStatus.INCOMPLETE, stopped.status)
            assertEquals("stopped_before_endpoint", stopped.reason)
            assertEquals(CurlCycleEndpointEvidence.NOT_CONFIRMED, stopped.endEvidence)
            assertNull(observer.finish())
        }
    }

    @Test fun duplicateAndBackwardSamplesDoNotAdvanceSignalOrChangeResults() {
        val trace = Trace(160.0).hold(800).cycle(45.0, 160.0)
        val reference = completed(replay(trace))
        val observer = CurlCycleObserver()
        val actual = mutableListOf<CurlCycleObservation>()
        trace.sampled().forEach {
            observer.advance(it.time, it.angle)?.let(actual::add)
            assertNull(observer.advance(it.time, 0.0))
            assertNull(observer.advance(it.time - 1, 180.0))
            assertEquals("non_increasing_timestamp", observer.lastInputIssue)
        }
        assertEquals(reference, completed(actual))
    }

    @Test fun invalidAnglesInterruptRatherThanFillMissingObservations() {
        for (invalid in listOf(null, Double.NaN, Double.POSITIVE_INFINITY, -1.0, 181.0)) {
            val observer = CurlCycleObserver()
            val samples = Trace(160.0).hold(800).move(700, 75.0).sampled()
            samples.forEach { observer.advance(it.time, it.angle) }
            assertTrue(observer.isActive)
            val event = observer.advance(samples.last().time + 83, invalid)!!
            assertEquals(CurlCycleObservationStatus.INTERRUPTED, event.status)
            assertEquals("invalid_selected_angle", event.reason)
            assertFalse(observer.isActive)
            assertNull(observer.finish())
        }
    }

    @Test fun timeAwareProcessingRetainsCycleCoverageAtNineAndTwelveHertz() {
        val trace = Trace(120.0).hold(800)
        repeat(3) { trace.cycle(45.0, 120.0) }
        val atNine = completed(replay(trace, 111))
        val atTwelve = completed(replay(trace, 83))
        assertEquals(3, atNine.size)
        assertEquals(3, atTwelve.size)
        atNine.zip(atTwelve).forEach { (a, b) ->
            assertEquals(a.minimumElbowDegrees, b.minimumElbowDegrees, 3.0)
            assertEquals(a.endExtensionDegrees!!, b.endExtensionDegrees!!, 3.0)
        }
    }

    @Test fun unconfirmedMovementTimesOutWithoutACompletion() {
        val observer = CurlCycleObserver(CurlCycleObserverConfig(maximumCycleDurationMs = 3000))
        val trace = Trace(160.0).hold(800).move(1000, 80.0).hold(5000)
        val events = trace.sampled().mapNotNull { observer.advance(it.time, it.angle) }
        assertTrue(completed(events).isEmpty())
        assertEquals("cycle_timeout", events.single().reason)
        assertNull(observer.finish())
    }
}
