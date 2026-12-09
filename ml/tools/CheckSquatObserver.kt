package com.repai.dataset.armcheck

import java.io.File

/** Real causal observer with squat settings: useful independent state checks. */
object CheckSquatObserver {
    @JvmStatic fun main(args: Array<String>) {
        val config = squatObserverSettings(File(args[0]))
        fun trace(bottom: Double): List<Pair<Long, Double>> {
            val result = mutableListOf(0L to 174.0)
            fun move(ms: Int, angle: Double) {
                val (start, before) = result.last()
                for (step in 100..ms step 100) result += start + step to before + (angle-before)*step/ms
            }
            move(1000, 174.0)
            repeat(8) { move(900, bottom); move(200, bottom); move(900, 174.0); move(500, 174.0) }
            move(1000, 174.0)
            return result
        }
        for (bottom in listOf(90.0, 140.0)) {
            val samples = trace(bottom)
            val observer = CurlCycleObserver(config)
            val events = samples.mapNotNull { (time, angle) -> observer.advance(time, angle) }
            check(events.count { it.status == CurlCycleObservationStatus.COMPLETED } == 8)
            check(observer.finish()?.status != CurlCycleObservationStatus.COMPLETED)
            val prefix = samples.take(samples.size/2)
            val prefixObserver = CurlCycleObserver(config)
            val partial = prefix.mapNotNull { (time, angle) -> prefixObserver.advance(time, angle) }
            check(partial == events.filter { it.confirmedAtMs <= prefix.last().first })
            check(events.all { it.startMs < it.flexionPeakMs && it.flexionPeakMs < it.endMs && it.endMs <= it.confirmedAtMs })
        }
        val still = CurlCycleObserver(config)
        check((0..50).mapNotNull { still.advance(it*100L, 174.0 + (it%3-1)*.5) }.isEmpty())
        check(still.finish() == null)
        val interrupted = CurlCycleObserver(config)
        val interruptedEvents = mutableListOf<CurlCycleObservation>()
        for ((time, angle) in trace(90.0).take(20))
            interrupted.advance(time, angle)?.let(interruptedEvents::add)
        interrupted.advance(2200L, null, "selected_leg_not_visible")?.let(interruptedEvents::add)
        check(interruptedEvents.none { it.status == CurlCycleObservationStatus.COMPLETED })
        check(interruptedEvents.any { it.status == CurlCycleObservationStatus.INTERRUPTED })
        println("Squat observer: reference/shallow eight-cycle traces, causal prefixes, ordered bounds, stillness, interrupted tracking and finish checks passed.")
    }
}
