package com.repai.dataset.armcheck

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class SquatMotionGuardTest {
    private val gson=GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create()
    private fun fixture()=checkNotNull(javaClass.getResourceAsStream("/squat_motion_regression.json"))
        .bufferedReader().use { JsonParser.parseString(it.readText()).asJsonObject }
    private fun frames(key:String)=fixture().getAsJsonObject(key).getAsJsonArray("frames")
        .map { gson.fromJson(it,SquatObservation::class.java) }
    private fun session(side:SquatSide=SquatSide.LEFT,guard:Boolean=true)=SquatReferenceSession(
        "squat_${side.wireName}_123_motion",side,123,emptyMap(),true,null,null,null,
        referenceFree=true,validateStandingMotion=guard)
    private fun replay(guard:Boolean):SquatCoachRecord {
        val s=session(guard=guard);frames("latest").forEach(s::append);return s.finish("test")
    }

    @Test fun ownerConfirmedSetupMovementIsExcludedAndTrueSquatBoundsStayUnchanged() {
        val expected=fixture().getAsJsonObject("latest")
        val r=replay(true)
        assertEquals(expected["expected_guarded_count"].asInt,r.detectedReps)
        val rejected=r.observations.filter { it.reason==SquatMotionGuard.REJECTION_REASON }
        assertEquals(expected.getAsJsonArray("expected_non_squat_start_ms").map { it.asLong },rejected.map { it.startMs })
        assertTrue(rejected.all { it.status==CurlCycleObservationStatus.INCOMPLETE })
        assertEquals(expected["expected_rejected_start_ms"].asLong,rejected.first().startMs)
        assertTrue(rejected.last().startMs>r.reps.last().motion.endMs) // Later standing/phone-handling movement, not a squat.
        assertEquals(expected.getAsJsonArray("expected_true_cycle_end_ms").map { it.asLong },r.reps.map { it.motion.endMs })
        assertEquals(expected.getAsJsonArray("expected_guarded_shallow_reps").map { it.asInt },
            r.reps.filter { it.result.state==SquatDepthState.SHALLOW }.map { it.number })
        assertTrue(CoachSetSummary.from(r).notes.any { it.contains("small movement") })
    }

    @Test fun historicalRecordsAreNotRescoredAndNewMotionProvenanceRoundtrips() {
        val old=replay(false)
        assertEquals(8,old.detectedReps);assertNull(old.motionValidation)
        assertEquals(old,SquatCoachJson.decode(SquatCoachJson.encode(old)))
        val guarded=replay(true)
        assertEquals(SquatMotionGuard.info,guarded.motionValidation)
        assertEquals(guarded,SquatCoachJson.decode(SquatCoachJson.encode(guarded)))
        val unknownRule=guarded.copy(motionValidation=SquatMotionGuard.info.copy(minimumHipLoweringThighLengths=.25))
        assertThrows(IllegalArgumentException::class.java) { SquatCoachJson.decode(SquatCoachJson.encode(unknownRule)) }
    }

    @Test fun extremelyShallowRealSquatIsPreservedRatherThanRequiringGoodDepthForCounting() {
        val f=frames("very_shallow")
        val event=gson.fromJson(fixture().getAsJsonObject("very_shallow")["event"],CurlCycleObservation::class.java)
        val input=SquatDepthInputAdapter.extract(f,event,SquatSide.RIGHT)
        assertTrue(input.eligible)
        val evidence=SquatMotionGuard.evaluate(f,event,SquatSide.RIGHT,input)
        assertFalse(evidence.reject)
        assertTrue(evidence.bottomKneeDegrees!!>140)
        assertEquals(fixture().getAsJsonObject("very_shallow")["expected_hip_lowering"].asDouble,
            evidence.hipLoweringThighLengths!!,1e-10)
        val s=session(SquatSide.RIGHT);f.forEach(s::append)
        val record=s.finish("test")
        assertEquals(1,record.detectedReps)
        assertEquals(SquatDepthState.SHALLOW,record.reps.single().result.state)
    }

    @Test fun uncertainEvidenceDoesNotSilentlyEraseAnOtherwiseCompletedCycle() {
        val f=frames("latest");val event=replay(false).reps.first().motion
        val input=SquatDepthInputAdapter.extract(f,event,SquatSide.LEFT)
        assertTrue(SquatMotionGuard.evaluate(f,event,SquatSide.LEFT,input).reject)
        assertFalse(SquatMotionGuard.evaluate(f,event,SquatSide.LEFT,input.copy(eligible=false)).reject)
        val weak=f.map { it.copy(landmarks=it.landmarks.map { p -> p.copy(visibility=.6,presence=.6) }) }
        assertFalse(SquatMotionGuard.evaluate(weak,event,SquatSide.LEFT,input).reject)
        assertFalse(SquatMotionGuard.evaluate(f.filter { it.timestampMs!=event.flexionPeakMs },event,SquatSide.LEFT,input).reject)
    }

    @Test fun mirroredLeftAndRightGeometryUseTheSameStandingMotionDecision() {
        val source=frames("latest")
        val mirrored=source.map { f -> f.copy(landmarks=f.landmarks.map { it.copy(index=it.index+1,x=1-it.x!!) }) }
        val s=session(SquatSide.RIGHT);mirrored.forEach(s::append)
        val r=s.finish("test")
        assertEquals(7,r.detectedReps)
        assertEquals(2,r.observations.count { it.reason==SquatMotionGuard.REJECTION_REASON })
        assertEquals(listOf(3,4),r.reps.filter { it.result.state==SquatDepthState.SHALLOW }.map { it.number })
    }

    @Test fun rejectedSetupDoesNotConsumeTargetAndEightVeryShallowRepsStillReachIt() {
        val end=fixture().getAsJsonObject("latest")["setup_end_ms"].asLong
        val setup=frames("latest").filter { it.timestampMs<=end }.map { f ->
            f.copy(landmarks=f.landmarks.map { it.copy(index=it.index+1,x=1-it.x!!) })
        }
        val s=session(SquatSide.RIGHT);setup.forEach(s::append)
        assertEquals(0,s.count)
        val real=frames("very_shallow");var after=setup.last().timestampMs+150
        repeat(9) {
            val start=real.first().timestampMs
            for(frame in real) {
                val time=after+frame.timestampMs-start
                s.append(frame.copy(timestampMs=time,sourceImageTimestampNs=time*1_000_000,receivedElapsedRealtimeMs=time))
            }
            after+=real.last().timestampMs-start+150
        }
        val r=s.finish("test")
        assertEquals(8,r.detectedReps)
        assertNotNull(r.assessmentClosedAtMs)
        assertEquals(8,r.reps.count { it.result.state==SquatDepthState.SHALLOW })
        assertEquals(1,r.observations.count { it.reason==SquatMotionGuard.REJECTION_REASON })
    }
}
