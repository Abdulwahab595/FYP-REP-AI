package com.repai.dataset.armcheck

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class SquatReferenceFreeTest {
    private fun session(view: Boolean=true, side: SquatSide=SquatSide.RIGHT) = SquatReferenceSession(
        "squat_${side.wireName}_123_direct", side, 123, emptyMap(), view, null, null, null, referenceFree=true)

    private fun frame(time: Long, knee: Double, thigh: Double, confidence: Double=.99): SquatObservation {
        val hipX = -sqrt(1-thigh*thigh)*100
        val hipY = -thigh*100
        val ankleAngle = atan2(hipY,hipX)-Math.toRadians(knee)
        val leg = listOf(
            LandmarkSample(24,.5+hipX/360,.55+hipY/640,0.0,confidence,confidence),
            LandmarkSample(26,.5,.55,0.0,confidence,confidence),
            LandmarkSample(28,.5+cos(ankleAngle)*100/360,.55+sin(ankleAngle)*100/640,0.0,confidence,confidence))
        return SquatObservation(time,time*1_000_000,time,FrameGeometry(640,360,90,360,640),leg)
    }

    private fun trace(bottoms: List<Pair<Double,Double>>, confidence: Double=.99): List<SquatObservation> {
        data class Point(val time: Long, val knee: Double, val thigh: Double)
        val points = mutableListOf(Point(0,175.0,.99),Point(750,175.0,.99))
        fun add(duration: Long, knee: Double, thigh: Double) {
            points += Point(points.last().time+duration,knee,thigh)
        }
        for ((knee,thigh) in bottoms) {
            add(1000,knee,thigh)
            add(500,knee,thigh)
            add(1000,175.0,.99)
            add(1000,175.0,.99)
        }
        var index = 0
        return (0L..points.last().time step 125).map { time ->
            while(index<points.lastIndex-1 && time>points[index+1].time) index++
            val a=points[index]
            val b=points[index+1]
            val fraction=(time-a.time).toDouble()/(b.time-a.time)
            frame(time,a.knee+(b.knee-a.knee)*fraction,a.thigh+(b.thigh-a.thigh)*fraction,confidence)
        }
    }

    private val deep=90.0 to .10
    private val shallow=115.0 to .55
    private fun record(bottoms: List<Pair<Double,Double>>, confidence: Double=.99): SquatCoachRecord {
        val s=session()
        trace(bottoms,confidence).forEach(s::append)
        return s.finish("test")
    }

    private fun live(rep: SquatCoachRep?=null, received: Long=1000, id: String="one") = SquatCoachLive(
        true,rep?.number ?: 0,true,false,null,rep,received,received,true,id,
        null,.99,true,SquatSide.RIGHT)

    @Test fun frozenRuleKeepsBoundariesAndUnknownMeasurementsDistinct() {
        fun evaluate(degrees: Double): SquatReferenceFreeDecision {
            val bottom=SquatThighInput(true,90.0,sin(Math.toRadians(degrees)),listOf(100,225,350),null)
            return SquatReferenceFreeDepth.assess(bottom,true)
        }
        assertEquals(SquatDepthState.REFERENCE_DEPTH,evaluate(-10.0).result.state)
        assertEquals(SquatDepthState.REFERENCE_DEPTH,evaluate(11.9).result.state)
        assertEquals(SquatDepthState.UNKNOWN,evaluate(12.1).result.state)
        assertEquals(SquatDepthState.UNKNOWN,evaluate(17.9).result.state)
        assertEquals(SquatDepthState.SHALLOW,evaluate(18.1).result.state)
        assertEquals(28.0,evaluate(28.0).thighDegreesAboveHorizontal!!,1e-10)
        assertNull(evaluate(28.0).result.uncalibratedScore)
        val supported=evaluate(28.0).bottom
        val sparse=supported.copy(supportTimesMs=listOf(0,100,400))
        assertEquals("bottom_tracking_gap",SquatReferenceFreeDepth.assess(sparse,true).result.reason)
        assertEquals(SquatDepthState.UNKNOWN,SquatReferenceFreeDepth.assess(supported,false).result.state)
        assertEquals(SquatDepthState.UNKNOWN,SquatReferenceFreeDepth.assess(supported.copy(eligible=false),true).result.state)
        assertEquals(SquatDepthState.UNKNOWN,SquatReferenceFreeDepth.assess(supported.copy(thighMedian=Double.NaN),true).result.state)
    }

    @Test fun firstCompletedCycleIsWorkingRepAndSavedRecordHasNoReferenceSetup() {
        val result=record(listOf(shallow))
        assertEquals(1,result.detectedReps)
        assertEquals("squat-coach-v3",result.schemaVersion)
        assertTrue(result.referenceAttempts!!.isEmpty())
        assertNull(result.depthReference)
        assertNull(result.model)
        assertEquals(SquatReferenceFreeDepth.info,result.depthRule)
        assertEquals(SquatDepthState.SHALLOW,result.reps.single().result.state)
        assertNotNull(result.reps.single().referenceFreeDecision)
        assertEquals(result,SquatCoachJson.decode(SquatCoachJson.encode(result)))
        assertEquals("0 / 8",SquatReferencePresentation.counter(live(),true))
    }

    @Test fun normalShallowAndBorderlineRepsKeepIndividualResults() {
        val result=record(listOf(deep,shallow,100.0 to sin(Math.toRadians(15.0))))
        assertEquals(3,result.detectedReps)
        assertEquals(listOf(SquatDepthState.REFERENCE_DEPTH,SquatDepthState.SHALLOW,SquatDepthState.UNKNOWN),
            result.reps.map { it.result.state })
        val summary=SquatCoachPresentation.summary(result)
        assertEquals(2,summary.assessed)
        assertEquals(1,summary.unknown)
        assertTrue(summary.next.contains("parallel"))
    }

    @Test fun eighthRepClosesAssessmentAndLaterMotionCannotAddCounts() {
        val result=record(List(9) { shallow })
        assertEquals(8,result.detectedReps)
        assertEquals(8,result.observations.count { it.status==CurlCycleObservationStatus.COMPLETED })
        assertNotNull(result.assessmentClosedAtMs)
        assertTrue(result.frames.last().timestampMs>result.assessmentClosedAtMs!!)
        assertEquals(result,SquatCoachJson.decode(SquatCoachJson.encode(result)))
    }

    @Test fun weakMeasurementsCountWithUnknownDepthAndMissingViewCannotProduceCorrection() {
        val weak=record(listOf(shallow),.6)
        assertEquals(1,weak.detectedReps)
        assertEquals(SquatDepthState.UNKNOWN,weak.reps.single().result.state)
        assertEquals(0,SquatCoachPresentation.summary(weak).assessed)
        assertNull(SquatReferenceSpeechPolicy(true).next(live(weak.reps.single()),1000))
        val view=session(view=false)
        trace(listOf(shallow)).forEach(view::append)
        assertEquals("side_view_not_confirmed",view.finish("test").reps.single().result.reason)
    }

    @Test fun leftSideAndMirroredRightSideUseTheSameDepthRule() {
        val source=trace(listOf(deep,shallow))
        val left=session(side=SquatSide.LEFT)
        source.map { observation -> observation.copy(landmarks=observation.landmarks.map {
            it.copy(index=it.index-1,x=1-it.x!!)
        }) }.forEach(left::append)
        val result=left.finish("test")
        assertEquals(2,result.detectedReps)
        assertEquals(listOf(SquatDepthState.REFERENCE_DEPTH,SquatDepthState.SHALLOW),result.reps.map { it.result.state })
        assertEquals("left",checkNotNull(SquatMovementReview.from(result)).arm)
    }

    @Test fun finishAndTrackingGapDoNotManufactureACompletedRep() {
        val stopped=session()
        trace(listOf(shallow)).filter { it.timestampMs<2100 }.forEach(stopped::append)
        val result=stopped.finish("test")
        assertEquals(0,result.detectedReps)
        assertSame(result,stopped.finish("retry"))
        val gap=session()
        trace(listOf(shallow)).filterNot { it.timestampMs in 1300L..2200L }.forEach(gap::append)
        val interrupted=gap.finish("test")
        assertEquals(0,interrupted.detectedReps)
        assertTrue(interrupted.observations.any { it.status==CurlCycleObservationStatus.INTERRUPTED })
    }

    @Test fun directVoiceUsesFreshCorrectionsAndHandlesTheEighthShallowRep() {
        val rep=record(listOf(shallow)).reps.single()
        val policy=SquatReferenceSpeechPolicy(true)
        assertEquals("READY",policy.next(live(),900)?.kind)
        val correction=policy.next(live(rep),1000)
        assertEquals("SHALLOW_DEPTH",correction?.kind)
        assertFalse(correction!!.text.contains("reference"))
        assertNull(policy.next(live(rep),1100))
        assertNull(policy.next(live(rep.copy(number=2),received=2000),2000))
        assertEquals("SHALLOW_DEPTH",policy.next(live(rep.copy(number=3),received=9500),9500)?.kind)
        assertEquals("SHALLOW_TARGET",policy.next(live(rep.copy(number=8),received=10000),10000)?.kind)
        assertNull(SquatReferenceSpeechPolicy(true).next(live(rep,received=1000),3100))
        assertNull(SquatReferenceSpeechPolicy(true).next(live(rep.copy(number=8)),3100))
    }

    @Test fun newRecordReviewRetainsAllWorkingRepsAndSavedUnknowns() {
        val result=record(listOf(deep,shallow,100.0 to sin(Math.toRadians(15.0))))
        val review=checkNotNull(SquatMovementReview.from(result))
        assertEquals(3,review.count)
        assertEquals(3,review.reps.size)
        assertEquals(2,review.initialRep)
        assertEquals(listOf(CurlIssueState.NOT_OBSERVED,CurlIssueState.PRESENT,CurlIssueState.UNKNOWN),
            review.reps.map { it.straightening })
        assertTrue(review.reps.all { it.clip!=null && it.clip!!.phasePeakMs!=null })
        assertNull(review.videoFileName)
        val invalid=result.copy(depthRule=null)
        assertThrows(IllegalArgumentException::class.java) { SquatCoachJson.decode(SquatCoachJson.encode(invalid)) }
    }
}
