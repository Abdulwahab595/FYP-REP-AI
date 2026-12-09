package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class SquatReferenceTest {
    private fun resource(name:String)=checkNotNull(javaClass.getResourceAsStream("/$name")).use { it.readBytes() }
    private fun model()=SquatReferenceModel.parse(resource(SquatReferenceModel.ASSET))
    private fun knee()=SquatModelBundle.parse(resource(SquatModelBundle.ASSET))
    private fun session(reference:SquatReferenceModel?=model(),old:SquatModelBundle?=knee(),view:Boolean=true,
        side:SquatSide=SquatSide.RIGHT)=SquatReferenceSession("squat_${side.wireName}_123_test",side,123,emptyMap(),view,old,reference,null)

    private fun frame(time:Long,knee:Double,thigh:Double,confidence:Double=.99):SquatObservation {
        val hx=-sqrt(1-thigh*thigh)*100;val hy=-thigh*100
        val angle=atan2(hy,hx)-Math.toRadians(knee)
        val leg=listOf(LandmarkSample(24,.5+hx/360,.55+hy/640,0.0,confidence,confidence),
            LandmarkSample(26,.5,.55,0.0,confidence,confidence),
            LandmarkSample(28,.5+cos(angle)*100/360,.55+sin(angle)*100/640,0.0,confidence,confidence))
        return SquatObservation(time,time*1_000_000,time,FrameGeometry(640,360,90,360,640),leg)
    }
    private fun trace(bottoms:List<Pair<Double,Double>>,start:Long=0):List<SquatObservation> {
        data class Point(val time:Long,val knee:Double,val thigh:Double)
        val points=mutableListOf(Point(start,175.0,.99),Point(start+750,175.0,.99))
        fun add(duration:Long,knee:Double,thigh:Double) { points+=Point(points.last().time+duration,knee,thigh) }
        for((k,t) in bottoms) { add(1000,k,t);add(500,k,t);add(1000,175.0,.99);add(1000,175.0,.99) }
        var index=0
        return (start..points.last().time step 125).map { time ->
            while(index<points.lastIndex-1 && time>points[index+1].time) index++
            val a=points[index];val b=points[index+1];val f=(time-a.time).toDouble()/(b.time-a.time)
            frame(time,a.knee+(b.knee-a.knee)*f,a.thigh+(b.thigh-a.thigh)*f)
        }
    }
    private val complete=90.0 to .10
    private val partial=125.0 to .65
    private fun run(bottoms:List<Pair<Double,Double>>)=session().also { s -> trace(bottoms).forEach(s::append) }.finish("test")
    private fun fixture():SquatCoachRecord {
        val root=JsonParser.parseString(resource("squat-reference-explored-phone-fixture.json").toString(Charsets.UTF_8)).asJsonObject
        return SquatCoachJson.decode(root["record"].toString())
    }
    private fun live(rep:SquatCoachRep?=null,status:SquatReferenceStatus=SquatReferenceStatus.READY,
        received:Long=1000,id:String="one",attempt:SquatReferenceAttempt?=null)=SquatCoachLive(
        true,rep?.number ?: 0,true,false,null,rep,received,received,true,id,
        SquatReferenceLive(SquatReferenceSnapshot(status,if(status==SquatReferenceStatus.READY) listOf(1,2) else emptyList(),
            .1,900,null,null),attempt?.number ?: 2,attempt,received),.99,true,SquatSide.RIGHT)

    @Test fun pinnedModelAndPythonParityAcross1681Pairs() {
        val m=model()
        assertEquals(.2,m.maximumReferenceDifference,0.0);assertEquals(150.0,m.minimumEndpointKnee,0.0)
        assertEquals(2000L,m.trackingLossTimeoutMs);assertFalse(m.info.generalizationValidated)
        val cases=JsonParser.parseString(resource("squat-reference-python-parity.json").toString(Charsets.UTF_8)).asJsonArray
        assertEquals(1681,cases.size())
        for(case in cases) {
            val p=case.asJsonObject;val f=p["feature"].asDouble;val ref=p["reference"].asDouble
            val actual=m.relativeScore(f-ref,true)
            assertEquals(p["expected"].asDouble,actual.uncalibratedScore!!,1e-12)
            assertEquals(p["state"].asString,actual.state.name)
        }
        assertThrows(IllegalArgumentException::class.java) { SquatReferenceModel.parse(resource(SquatReferenceModel.ASSET)+byteArrayOf(32)) }
        for(value in listOf<Double?>(null,Double.NaN,Double.POSITIVE_INFINITY,2.01,-2.01))
            assertEquals(SquatDepthState.UNKNOWN,m.relativeScore(value,true).state)
        assertEquals(SquatDepthState.UNKNOWN,m.relativeScore(.9,false).state)
    }

    @Test fun exploredPhoneReplaySeparatesTwoSupportsAndFindsThreePartialWorkingReps() {
        val source=fixture();val s=session();source.frames.forEach(s::append);val result=s.finish("test")
        assertEquals(2,result.referenceAttempts!!.size);assertEquals(listOf(1,2),result.depthReference!!.supportAttemptNumbers)
        assertEquals(-.25506693634089694,result.depthReference!!.targetThighFeature!!,1e-10)
        assertEquals(3,result.detectedReps)
        assertEquals(listOf(SquatDepthState.SHALLOW,SquatDepthState.SHALLOW,SquatDepthState.SHALLOW),result.reps.map { it.result.state })
        val expected=listOf(.9986068796989159,.9986060280988585,.999996274574344)
        result.reps.zip(expected).forEach { (rep,score) -> assertEquals(score,rep.result.uncalibratedScore!!,1e-12) }
        assertEquals(result,SquatCoachJson.decode(SquatCoachJson.encode(result)))
        // Legacy exported records remain readable with their original five counts.
        assertEquals(5,source.detectedReps)
    }

    @Test fun normalPartialNormalPartialQueriesUseFrozenReferenceWithoutRefitting() {
        val result=run(listOf(complete,complete,complete,partial,complete,partial))
        assertEquals(4,result.detectedReps)
        assertEquals(listOf(SquatDepthState.REFERENCE_DEPTH,SquatDepthState.SHALLOW,
            SquatDepthState.REFERENCE_DEPTH,SquatDepthState.SHALLOW),result.reps.map { it.result.state })
        assertTrue(result.reps.all { it.referenceDecision!!.supportAttemptNumbers==listOf(1,2) })
        assertTrue(result.reps.all { it.referenceDecision!!.referenceThighFeature==result.depthReference!!.targetThighFeature })
    }

    @Test fun geometryFeaturesAreInvariantToMirrorScaleAndSideRelabeling() {
        val source=fixture();val event=source.reps[2].motion
        val q=SquatDepthInputAdapter.extract(source.frames,event,SquatSide.RIGHT)
        val original=SquatBottomGeometry.extract(source.frames,event,SquatSide.RIGHT,q)
        assertTrue(original.eligible)
        val transformed=source.frames.map { f -> f.copy(geometry=f.geometry.copy(processedWidth=f.geometry.processedWidth*2,
            processedHeight=f.geometry.processedHeight*2),landmarks=f.landmarks.map { p ->
            p.copy(index=p.index-1,x=1-p.x!!) }) }
        val actual=SquatBottomGeometry.extract(transformed,event,SquatSide.LEFT,
            SquatDepthInputAdapter.extract(transformed,event,SquatSide.LEFT))
        assertEquals(original.thighMedian!!,actual.thighMedian!!,1e-12)
        assertEquals(original.kneeMedian!!,actual.kneeMedian!!,1e-10)
        val unreliable=source.frames.map { f -> f.copy(landmarks=f.landmarks.map { it.copy(presence=.79) }) }
        assertFalse(SquatBottomGeometry.extract(unreliable,event,SquatSide.RIGHT,
            SquatDepthInputAdapter.extract(unreliable,event,SquatSide.RIGHT)).eligible)
    }

    @Test fun shallowUnreliableAndWrongSideCannotBecomeReference() {
        val shallow=run(listOf(partial,partial))
        assertEquals(0,shallow.detectedReps);assertTrue(shallow.depthReference!!.supportAttemptNumbers.isEmpty())
        assertTrue(shallow.referenceAttempts!!.all { !it.acceptedAsCandidate })
        val s=session();trace(listOf(complete,complete)).map { f -> f.copy(landmarks=f.landmarks.map { it.copy(visibility=.6) }) }.forEach(s::append)
        val weak=s.finish("test");assertEquals(0,weak.detectedReps);assertTrue(weak.referenceAttempts!!.all { !it.acceptedAsCandidate })
        val other=session(side=SquatSide.LEFT);trace(listOf(complete,complete)).forEach(other::append)
        assertEquals(0,other.finish("test").referenceAttempts!!.size)
    }

    @Test fun inconsistentCompleteCandidatesReplaceRatherThanAverageDifferentDepths() {
        val result=run(listOf(90.0 to -.2,complete,complete))
        assertEquals(0,result.detectedReps);assertEquals(3,result.referenceAttempts!!.size)
        assertEquals("reference_depths_differ_repeat",result.referenceAttempts!![1].reason)
        assertEquals(listOf(2,3),result.depthReference!!.supportAttemptNumbers)
        assertEquals(SquatReferenceStatus.READY,result.depthReference!!.status)
    }

    @Test fun missingEitherModelOrViewIsExplicitCountOnlyAndNeverCorrect() {
        for(s in listOf(session(reference=null),session(old=null),session(view=false))) {
            trace(listOf(complete,partial)).forEach(s::append);val result=s.finish("test")
            assertEquals(2,result.detectedReps);assertEquals(SquatReferenceStatus.UNAVAILABLE,result.depthReference!!.status)
            assertTrue(result.reps.all { it.result.state==SquatDepthState.UNKNOWN })
            assertTrue(result.referenceAttempts!!.isEmpty())
        }
    }

    @Test fun trackingLossInvalidatesTargetAndDoesNotSilentlyCalibrateWorkingReps() {
        val s=session();val setup=trace(listOf(complete,complete));setup.forEach(s::append)
        assertEquals(SquatReferenceStatus.READY,s.referenceStatus)
        val next=trace(listOf(complete,partial),setup.last().timestampMs+3000)
        next.forEach(s::append);val result=s.finish("test")
        assertEquals(SquatReferenceStatus.LOST,result.depthReference!!.status);assertEquals(2,result.detectedReps)
        assertTrue(result.reps.all { it.result.reason=="reference_lost" && it.result.state==SquatDepthState.UNKNOWN })
        assertEquals(2,result.referenceAttempts!!.size)
        assertEquals(SquatReferenceStatus.COLLECTING,session().referenceStatus)
    }

    @Test fun geometryChangeAndSustainedHiddenLegInvalidateButBriefLossDoesNot() {
        val setup=trace(listOf(complete,complete))
        val changed=session();setup.forEach(changed::append)
        changed.append(frame(setup.last().timestampMs+125,175.0,.99).let { it.copy(geometry=it.geometry.copy(processedWidth=720)) })
        assertEquals(SquatReferenceStatus.LOST,changed.referenceStatus)
        val brief=session();setup.forEach(brief::append)
        for(i in 1..5) brief.append(frame(setup.last().timestampMs+i*125,175.0,.99,.1))
        brief.append(frame(setup.last().timestampMs+750,175.0,.99))
        assertEquals(SquatReferenceStatus.READY,brief.referenceStatus)
        val long=session();setup.forEach(long::append)
        for(i in 1..18) long.append(frame(setup.last().timestampMs+i*125,175.0,.99,.1))
        assertEquals(SquatReferenceStatus.LOST,long.referenceStatus)
    }

    @Test fun targetEightFreezesCountAndAssessmentsWhileKeepingRawFrames() {
        val result=run(List(2){complete}+List(8){partial}+List(2){complete})
        assertEquals(8,result.detectedReps);assertNotNull(result.assessmentClosedAtMs)
        assertEquals(10,result.observations.count { it.status==CurlCycleObservationStatus.COMPLETED })
        assertTrue(result.frames.last().timestampMs>result.assessmentClosedAtMs!!+4000)
        assertEquals(SquatReferenceStatus.READY,result.depthReference!!.status)
        assertEquals(result,SquatCoachJson.decode(SquatCoachJson.encode(result)))
    }

    @Test fun weakWorkingMeasurementsCountButDoNotSpeakOrCountAsCorrect() {
        val setup=trace(listOf(complete,complete));val s=session();setup.forEach(s::append)
        trace(listOf(partial),setup.last().timestampMs+125).map { f ->
            f.copy(landmarks=f.landmarks.map { it.copy(visibility=.6) }) }.forEach(s::append)
        val result=s.finish("test");assertEquals(1,result.detectedReps)
        assertEquals(SquatDepthState.UNKNOWN,result.reps.single().result.state)
        assertEquals(0,SquatCoachPresentation.summary(result).assessed)
        assertNull(SquatReferenceSpeechPolicy().next(live(result.reps.single()),1000))
    }

    @Test fun longTrackingLossDuringSetupDiscardsEarlierCandidate() {
        val first=trace(listOf(complete));val s=session();first.forEach(s::append)
        assertEquals(listOf(1),s.snapshot().supportAttemptNumbers)
        trace(listOf(complete),first.last().timestampMs+3000).forEach(s::append)
        assertEquals(SquatReferenceStatus.COLLECTING,s.referenceStatus)
        assertEquals(listOf(2),s.snapshot().supportAttemptNumbers)
        assertEquals(0,s.count)
    }

    @Test fun finishIsIdempotentDoesNotInventRepsAndRecordsOnlyOwnSpeech() {
        val s=session();trace(listOf(complete,complete,partial)).filter { it.timestampMs<9500 }.forEach(s::append)
        s.noteSpeech(SquatSpeechAttempt(s.id,"READY","test",null,1000,"queued_by_tts"))
        s.noteSpeech(SquatSpeechAttempt("other","READY","test",null,1000,"queued_by_tts"))
        val record=s.finish("test");assertEquals(0,record.detectedReps);assertEquals(1,record.speechAttempts.size)
        assertSame(record,s.finish("again"));assertThrows(IllegalStateException::class.java) { s.append(frame(10000,90.0,.1)) }
    }

    @Test fun clearTrackingNeedsTimeAndSamplesAndResetsOnWeakView() {
        val r=SquatTrackingReadiness();val good=SquatLegMeasurement(175.0,.99,null)
        assertFalse(r.advance(0,good));assertFalse(r.advance(150,good));assertTrue(r.advance(300,good))
        assertFalse(r.advance(300,good));assertFalse(r.advance(450,good.copy(confidence=.79)))
        assertFalse(r.advance(600,good));assertFalse(r.advance(750,good));assertTrue(r.advance(900,good))
        assertFalse(r.advance(1500,good));r.reset();assertFalse(r.advance(1650,good))
    }

    @Test fun workingSpeechIsFreshSpecificCooledDownAndResetPerSession() {
        val rep=run(listOf(complete,complete,partial)).reps.single();val policy=SquatReferenceSpeechPolicy()
        val cue=policy.next(live(rep),1000);assertEquals("SHALLOW_DEPTH",cue?.kind)
        assertTrue(cue!!.text.contains("toward your reference depth"));assertEquals(1,cue.repNumber)
        assertNull(policy.next(live(rep),1100));assertNull(policy.next(live(rep.copy(number=2),received=2000),2000))
        assertEquals("SHALLOW_DEPTH",policy.next(live(rep.copy(number=3),received=9500),9500)?.kind)
        assertEquals("SHALLOW_DEPTH",policy.next(live(rep,id="new",received=9600),9600)?.kind)
        assertNull(SquatReferenceSpeechPolicy().next(live(rep),3100))
        assertNull(SquatReferenceSpeechPolicy().next(live(rep),999))
        assertNull(SquatReferenceSpeechPolicy().next(live(rep.copy(result=SquatDepthScore(SquatDepthState.UNKNOWN,null,"uncertain"))),1000))
        assertNull(SquatReferenceSpeechPolicy().next(live(rep).copy(recording=false),1000))
    }

    @Test fun eighthShallowCorrectionIsNotMaskedByTargetAnnouncement() {
        val rep=run(listOf(complete,complete,partial)).reps.single().copy(number=8)
        val policy=SquatReferenceSpeechPolicy();val cue=policy.next(live(rep),1000)
        assertEquals("SHALLOW_TARGET",cue?.kind);assertTrue(cue!!.text.contains("Go a little lower"))
        assertNull(policy.next(live(rep),1100))
        val unknown=rep.copy(result=SquatDepthScore(SquatDepthState.UNKNOWN,null,"uncertain"))
        assertFalse(SquatReferenceSpeechPolicy().next(live(unknown),1000)!!.text.contains("lower"))
    }

    @Test fun referenceGuidanceAndLostReferenceAreDistinctFromWorkingMistakeCues() {
        val result=run(listOf(complete,complete));val policy=SquatReferenceSpeechPolicy()
        assertEquals("READY",policy.next(live(status=SquatReferenceStatus.COLLECTING),1000)?.kind)
        assertNull(policy.next(live(status=SquatReferenceStatus.COLLECTING),1100))
        assertEquals("REFERENCE_ONE",policy.next(live(status=SquatReferenceStatus.COLLECTING,attempt=result.referenceAttempts!![0]),1000)?.kind)
        assertEquals("REFERENCE_READY",policy.next(live(),1100)?.kind)
        assertNull(policy.next(live(),1200))
        assertEquals("REFERENCE_LOST",policy.next(live(status=SquatReferenceStatus.LOST,received=2000),2000)?.kind)
        assertNull(policy.next(live(status=SquatReferenceStatus.LOST,received=2000),2100))
    }
}
