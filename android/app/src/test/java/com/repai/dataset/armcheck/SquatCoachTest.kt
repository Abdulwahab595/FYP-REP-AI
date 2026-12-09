package com.repai.dataset.armcheck

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class SquatCoachTest {
    private fun bytes()=checkNotNull(javaClass.getResourceAsStream("/squat_depth_preview_v1.json")).use { it.readBytes() }
    private fun model()=SquatModelBundle.parse(bytes())
    private fun session(side:SquatSide=SquatSide.LEFT,view:Boolean=true,bundle:SquatModelBundle?=model())=
        SquatCoachSession("squat_${side.wireName}_123_test",side,123,emptyMap(),view,bundle,if(bundle==null) "test_missing" else null)

    private fun frame(time:Long,angle:Double,confidence:Double=.99,side:SquatSide=SquatSide.LEFT):SquatObservation {
        val radians=Math.toRadians(angle)
        val selected=listOf(
            LandmarkSample(side.joints[0],.4+sin(radians)*100/360,.6+cos(radians)*100/640,0.0,confidence,confidence),
            LandmarkSample(side.joints[1],.4,.6,0.0,confidence,confidence),
            LandmarkSample(side.joints[2],.4,.6+100.0/640,0.0,confidence,confidence))
        val other=if(side==SquatSide.LEFT) SquatSide.RIGHT else SquatSide.LEFT
        val still=listOf(LandmarkSample(other.joints[0],.3,.4,0.0,.99,.99),
            LandmarkSample(other.joints[1],.3,.6,0.0,.99,.99),LandmarkSample(other.joints[2],.3,.8,0.0,.99,.99))
        return SquatObservation(time,time*1_000_000,time,FrameGeometry(640,360,90,360,640),selected+still)
    }

    private fun trace(reps:Int=8,bottom:Double=90.0,interval:Long=125,confidence:Double=.99,
        side:SquatSide=SquatSide.LEFT):List<SquatObservation> {
        val points=mutableListOf(0L to 175.0,750L to 175.0)
        fun move(duration:Long,angle:Double) { points+=points.last().first+duration to angle }
        repeat(reps) { move(1000,bottom);move(250,bottom);move(1000,175.0);move(750,175.0) }
        var segment=0
        return (0L..points.last().first step interval).map { time ->
            while(segment<points.lastIndex-1 && time>points[segment+1].first) segment++
            val (a,x)=points[segment];val (b,y)=points[segment+1]
            frame(time,x+(y-x)*(time-a).toDouble()/(b-a),confidence,side)
        }
    }
    private fun record(frames:List<SquatObservation>,selected:SquatSide=SquatSide.LEFT,
        view:Boolean=true,bundle:SquatModelBundle?=model()):SquatCoachRecord {
        val session=session(selected,view,bundle);frames.forEach(session::append);return session.finish("test")
    }

    @Test fun exportedBundlePinsFrozenModelAndQualityContract() {
        val bundle=model();val root=JsonParser.parseString(bytes().toString(Charsets.UTF_8)).asJsonObject
        assertEquals("60ab40012a9d57e26386e2d9e172807252f16e17a8e5922e22a356cd72bd6d40",bundle.info.sourceModelSha256)
        assertFalse(bundle.info.generalizationValidated)
        assertEquals(Gson().toJsonTree(SquatCoachSettings.observer),root["observer"])
        val quality=root.getAsJsonObject("quality")
        assertEquals(SquatCoachSettings.MINIMUM_JOINT_CONFIDENCE,quality["minimum_joint_confidence"].asDouble,0.0)
        assertEquals(SquatCoachSettings.MINIMUM_RELIABLE_FRACTION,quality["minimum_reliable_fraction"].asDouble,0.0)
        assertEquals(SquatCoachSettings.MINIMUM_RELIABLE_SAMPLES,quality["minimum_reliable_samples"].asInt)
        assertEquals(SquatCoachSettings.MAXIMUM_RELIABLE_GAP_MS,quality["maximum_reliable_gap_ms"].asLong)
        assertEquals(SquatCoachSettings.BOTTOM_NEIGHBOURHOOD_MS,quality["bottom_neighbourhood_ms"].asLong)
        assertEquals(SquatCoachSettings.MINIMUM_RELIABLE_BOTTOM_SAMPLES,quality["minimum_reliable_bottom_samples"].asInt)
        assertFalse(root["score_is_calibrated_confidence"].asBoolean)
    }

    @Test fun editedAssetIsRejectedBeforeItCanEnableCorrections() {
        val edited=bytes()+byteArrayOf(32)
        assertThrows(IllegalArgumentException::class.java) { SquatModelBundle.parse(edited) }
    }

    @Test fun pixelGeometryIsCorrectForPortraitFramesAndHorizontalMirroring() {
        val original=frame(0,125.0)
        assertEquals(125.0,SquatGeometry.measure(original,SquatSide.LEFT).kneeDegrees!!,1e-10)
        val mirrored=original.copy(landmarks=original.landmarks.map { it.copy(x=1-it.x!!) })
        assertEquals(125.0,SquatGeometry.measure(mirrored,SquatSide.LEFT).kneeDegrees!!,1e-10)
        val bad=original.copy(geometry=original.geometry.copy(processedWidth=640))
        assertTrue(kotlin.math.abs(125-SquatGeometry.measure(bad,SquatSide.LEFT).kneeDegrees!!)>5)
    }

    @Test fun missingOutOfFrameDegenerateAndHiddenLegAreNotInvented() {
        val original=frame(0,125.0)
        assertEquals("missing_leg_landmarks",SquatGeometry.measure(original.copy(landmarks=emptyList()),SquatSide.LEFT).issue)
        val out=original.copy(landmarks=original.landmarks.map { if(it.index==23) it.copy(x=1.1) else it })
        assertEquals("invalid_leg_landmarks",SquatGeometry.measure(out,SquatSide.LEFT).issue)
        val degenerate=original.copy(landmarks=original.landmarks.map { if(it.index==23) it.copy(x=.4,y=.6) else it })
        assertEquals("degenerate_leg_geometry",SquatGeometry.measure(degenerate,SquatSide.LEFT).issue)
        assertEquals("leg_not_reliable_for_counting",SquatGeometry.measure(frame(0,125.0,.4),SquatSide.LEFT).issue)
    }

    @Test fun eightReferenceAndEightShallowCyclesCountOnEitherSelectedSide() {
        for(side in SquatSide.entries) for((bottom,state) in listOf(90.0 to SquatDepthState.REFERENCE_DEPTH,145.0 to SquatDepthState.SHALLOW)) {
            val record=record(trace(bottom=bottom,side=side),selected=side)
            assertEquals("$side $bottom",8,record.detectedReps)
            assertTrue(record.reps.all { it.input.eligible && it.result.state==state })
            assertTrue(record.reps.all { it.motion.endMs<=it.motion.confirmedAtMs })
        }
    }

    @Test fun otherLegCannotReplaceTheExplicitWorkingLeg() {
        val record=record(trace(reps=2,side=SquatSide.LEFT),selected=SquatSide.RIGHT)
        assertEquals(0,record.detectedReps)
    }

    @Test fun countingContinuesWhenDepthViewOrModelIsUnavailable() {
        val frames=trace(reps=2)
        val unconfirmed=record(frames,view=false)
        val unavailable=record(frames,bundle=null)
        assertEquals(2,unconfirmed.detectedReps);assertEquals(2,unavailable.detectedReps)
        assertTrue(unconfirmed.reps.all { it.result.state==SquatDepthState.UNKNOWN && it.result.reason=="side_view_not_confirmed" })
        assertTrue(unavailable.reps.all { it.result.state==SquatDepthState.UNKNOWN && it.result.reason=="model_unavailable" })
        assertEquals(2,SquatCoachPresentation.summary(unavailable).unknown)
    }

    @Test fun lowConfidenceAndSlowSamplingRemainUnassessedWithoutLosingObservedCount() {
        val low=record(trace(reps=2,confidence=.6))
        val slow=record(trace(reps=2,interval=250))
        assertEquals(2,low.detectedReps);assertEquals(2,slow.detectedReps)
        assertTrue(low.reps.all { it.result.state==SquatDepthState.UNKNOWN && "low_reliable_fraction" in it.input.reasons })
        assertTrue(slow.reps.all { it.result.state==SquatDepthState.UNKNOWN && "bottom_not_reliably_observed" in it.input.reasons })
    }

    @Test fun finishIsIdempotentAndDoesNotCompleteAnUnfinishedRep() {
        val session=session();trace(reps=1).filter { it.timestampMs<=2200 }.forEach(session::append)
        val result=session.finish("manual_finish")
        assertEquals(0,result.detectedReps)
        assertTrue(result.observations.any { it.status!=CurlCycleObservationStatus.COMPLETED })
        assertSame(result,session.finish("other_reason"))
        assertThrows(IllegalStateException::class.java) { session.append(frame(2300,130.0)) }
    }

    @Test fun gapInterruptsMotionAndSummaryDoesNotCountItAsCorrect() {
        val frames=trace(reps=1).filterNot { it.timestampMs in 1400L..2000L }
        val result=record(frames)
        assertEquals(0,result.detectedReps)
        assertTrue(result.observations.any { it.status==CurlCycleObservationStatus.INTERRUPTED })
        assertEquals(0,SquatCoachPresentation.summary(result).assessed)
    }

    @Test fun qualityRejectsChangedGeometryAndOutOfOrderObservationClocks() {
        val record=record(trace(reps=1));val event=record.reps.single().motion
        val first=record.frames.indexOfFirst { it.timestampMs==event.startMs }
        val geometry=record.frames.toMutableList()
        geometry[first]=geometry[first].copy(geometry=geometry[first].geometry.copy(processedHeight=800))
        assertEquals(listOf("geometry_changed"),SquatDepthInputAdapter.extract(geometry,event,SquatSide.LEFT).reasons)
        val duplicate=record.frames.toMutableList();duplicate.add(first,duplicate[first])
        assertEquals(listOf("invalid_observation_times"),SquatDepthInputAdapter.extract(duplicate,event,SquatSide.LEFT).reasons)
    }

    @Test fun savedRecordRoundTripsAndRejectsInconsistentCount() {
        val session=session();trace(reps=2,bottom=145.0).forEach(session::append)
        session.noteSpeech(SquatSpeechAttempt(session.id,"SHALLOW_DEPTH","test",1,4000,"queued_by_tts"))
        session.noteSpeech(SquatSpeechAttempt("different","SHALLOW_DEPTH","test",1,4000,"queued_by_tts"))
        val result=session.finish("test")
        assertEquals(result,SquatCoachJson.decode(SquatCoachJson.encode(result)))
        assertEquals(1,result.speechAttempts.size)
        assertThrows(IllegalArgumentException::class.java) { SquatCoachJson.decode(SquatCoachJson.encode(result.copy(detectedReps=3))) }
        val summary=SquatCoachPresentation.summary(result)
        assertEquals(2,summary.shallow);assertEquals(summary.count,summary.assessed+summary.unknown)
    }

    private fun live(rep:SquatCoachRep?,id:String="one",received:Long=1000,count:Int=rep?.number ?: 0)=
        SquatCoachLive(true,count,true,false,null,rep,received,1000,true,id)

    @Test fun speechRequiresNewFreshAssessedIssueAndRespectsCooldownAndReset() {
        val rep=record(trace(reps=1,bottom=145.0)).reps.single()
        val policy=SquatCoachSpeechPolicy()
        assertEquals("SHALLOW_DEPTH",policy.next(live(rep),1000)?.kind)
        assertNull(policy.next(live(rep),1100))
        assertNull(policy.next(live(rep.copy(number=2),received=2000),2000))
        assertEquals("SHALLOW_DEPTH",policy.next(live(rep.copy(number=3),received=9500),9500)?.kind)
        assertEquals("SHALLOW_DEPTH",policy.next(live(rep,id="new",received=9600),9600)?.kind)
        assertNull(SquatCoachSpeechPolicy().next(live(rep,received=1000),3100))
        assertNull(SquatCoachSpeechPolicy().next(live(rep,received=1000),999))
        assertNull(SquatCoachSpeechPolicy().next(live(rep.copy(result=SquatDepthScore(SquatDepthState.UNKNOWN,null,"tracking"))),1000))
    }

    @Test fun readyAndTargetAnnouncementsAreOncePerSetAndTargetTakesPriority() {
        val policy=SquatCoachSpeechPolicy()
        assertEquals("READY",policy.next(live(null),1000)?.kind)
        assertNull(policy.next(live(null),1100))
        val eighth=record(trace(reps=1,bottom=145.0)).reps.single().copy(number=8)
        assertEquals("TARGET_REACHED",policy.next(live(eighth),1200)?.kind)
        assertNull(policy.next(live(eighth),1300))
        assertNull(policy.next(live(eighth).copy(recording=false),1400))
    }
}
