package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import com.repai.dataset.rep.ShoulderPressMotionEvent
import com.repai.dataset.rep.ShoulderPressMotionStatus
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class ShoulderCoachTest {
    private fun bytes()=checkNotNull(javaClass.getResourceAsStream("/shoulder_extension_model_v1.json")).use { it.readBytes() }
    private fun model()=ShoulderExtensionModel.parse(bytes())
    private fun frame(t: Long,angle: Double): ArmObservation {
        val points=(0..32).map { LandmarkSample(it,.5,.5,0.0,.99,.99) }.toMutableList()
        fun put(i: Int,x: Double,y: Double) { points[i]=LandmarkSample(i,x/360,y/640,0.0,.99,.99) }
        for((shoulder,elbow,wrist,hip,sign) in listOf(listOf(11,13,15,23,-1),listOf(12,14,16,24,1))) {
            val x=180+sign*54.0;val ex=x+sign*60
            val a=Math.toRadians(180-angle)
            put(shoulder,x,220.0);put(elbow,ex,220.0);put(wrist,ex+sign*60*cos(a),220-60*sin(a));put(hip,x,400.0)
        }
        put(0,180.0,120.0)
        return ArmObservation(t,t*1_000_000,t,FrameGeometry(360,640,0,360,640),points,
            ArmGeometry.angles(points),ArmGeometry.angles(points,360.0,640.0))
    }
    private fun stream(peaks: List<Double>): List<ArmObservation> = (0L..peaks.size*2400L step 100).map { t ->
        val n=minOf((t/2400).toInt(),peaks.lastIndex);val p=t%2400
        val angle=when { p<300 -> 70.0;p<1000 -> 70+(peaks[n]-70)*(p-300)/700.0
            p<1100 -> peaks[n];p<1900 -> peaks[n]-(peaks[n]-70)*(p-1100)/800.0;else -> 70.0 }
        frame(t,angle)
    }
    private fun session(m: ShoulderExtensionModel?=model(),view: Boolean=true,target: Int=8)=
        ShoulderCoachSession("press_1_test",1,emptyMap(),view,m,null,target)

    @Test fun exportedScoresMatchAll58FrozenFixtures() {
        val fixtures=checkNotNull(javaClass.getResourceAsStream("/shoulder-scoring-fixtures.json")).bufferedReader()
            .use { JsonParser.parseReader(it).asJsonObject }
        assertEquals(ShoulderExtensionModel.SHA256,fixtures["model_sha256"].asString)
        val rows=fixtures.getAsJsonArray("fixtures");assertEquals(58,rows.size())
        for(row in rows) {
            val r=row.asJsonObject
            val score=ShoulderExtensionMath.assess(r.getAsJsonArray("features")[0].asDouble,true,model().parameters)
            assertEquals(r["expected_score"].asDouble,score.errorScore!!,1e-12)
        }
    }
    @Test fun changedModelBytesAreRejected() {
        try { ShoulderExtensionModel.parse(bytes()+byteArrayOf(32));fail("Changed asset accepted") }
        catch(expected: IllegalArgumentException) { }
    }
    @Test fun percentileUsesLinearInterpolation() { assertEquals(27.0,ShoulderExtensionMath.percentile90(listOf(30.0,0.0,20.0,10.0)),1e-12) }
    @Test fun uncertaintyAndInvalidFeaturesNeverBecomeCorrect() {
        val p=model().parameters
        assertEquals(ShoulderExtensionState.UNKNOWN,ShoulderExtensionMath.assess(125.2871603012549,true,p).state)
        for(x in listOf(null,Double.NaN,-1.0,181.0)) {
            val r=ShoulderExtensionMath.assess(x,true,p);assertEquals(ShoulderExtensionState.UNKNOWN,r.state);assertNull(r.errorScore)
        }
        assertEquals(ShoulderExtensionState.UNKNOWN,ShoulderExtensionMath.assess(150.0,false,p).state)
    }
    @Test fun mixedSetCountsAndKeepsIndividualModelResults() {
        val s=session();stream(listOf(150.0,110.0,150.0,110.0)).forEach(s::append)
        val r=s.finish("manual_finish")
        assertEquals(4,r.detectedReps)
        assertEquals(listOf(ShoulderExtensionState.REFERENCE_EXTENSION,ShoulderExtensionState.INCOMPLETE_EXTENSION,
            ShoulderExtensionState.REFERENCE_EXTENSION,ShoulderExtensionState.INCOMPLETE_EXTENSION),r.reps.map { it.result.state })
        assertTrue(r.reps.all { it.input.eligible });assertSame(r,s.finish("again"))
        assertEquals(r,ShoulderCoachJson.decode(ShoulderCoachJson.encode(r)))
    }
    @Test fun targetFreezesAssessmentWhileRawCaptureContinues() {
        val s=session();val frames=stream(List(9) { 150.0 });frames.forEach(s::append)
        val r=s.finish("manual_finish")
        assertEquals(8,r.detectedReps);assertEquals(frames.size,r.frames.size);assertNotNull(r.assessmentClosedAtMs)
    }
    @Test fun missingModelStillCountsButNeverLabelsCorrect() {
        val s=session(null);stream(listOf(150.0,110.0)).forEach(s::append)
        val r=s.finish("manual_finish");assertEquals(2,r.detectedReps)
        assertTrue(r.reps.all { it.result.state==ShoulderExtensionState.UNKNOWN && it.result.reason=="model_unavailable" })
    }
    @Test fun unconfirmedViewKeepsCountingAndRemovesFormJudgments() {
        val s=session(view=false);stream(listOf(150.0)).forEach(s::append)
        val r=s.finish("manual_finish");assertEquals(1,r.detectedReps)
        assertEquals("front_view_not_confirmed",r.reps.single().result.reason)
    }
    private fun event()=ShoulderPressMotionEvent(ShoulderPressMotionStatus.COMPLETED,"test",0,300,600,600,0,70.0,150.0,70.0,7)
    @Test fun hiddenJointInsideCycleMakesInputUnavailable() {
        val rows=(0L..600L step 100).map { frame(it,100.0) }.toMutableList()
        rows[3]=rows[3].copy(landmarks=rows[3].landmarks.map { if(it.index==16) it.copy(visibility=.1) else it })
        assertFalse(ShoulderExtensionInputAdapter.extract(rows,event()).eligible)
    }
    @Test fun tooFewSamplesOrGapMakesInputUnavailable() {
        assertFalse(ShoulderExtensionInputAdapter.extract(listOf(frame(0,100.0),frame(600,100.0)),event()).eligible)
        val rows=listOf(0L,30,60,90,120,600).map { frame(it,100.0) }
        assertEquals(listOf("model_measurement_gap"),ShoulderExtensionInputAdapter.extract(rows,event()).reasons)
    }
    @Test fun geometryChangeCannotBeSilentlyScored() {
        val rows=(0L..600L step 100).map { frame(it,100.0) }.toMutableList()
        rows[3]=rows[3].copy(geometry=FrameGeometry(640,360,0,640,360))
        assertEquals(listOf("geometry_changed"),ShoulderExtensionInputAdapter.extract(rows,event()).reasons)
    }
    private fun live(number: Int,state: ShoulderExtensionState,received: Long=10000): ShoulderCoachLive {
        val rep=ShoulderCoachRep(number,event(),ShoulderExtensionInput(110.0,true,emptyList(),7,100),
            ShoulderExtensionScore(state,.99,"test"))
        return ShoulderCoachLive(true,number,true,false,null,rep,received,1000,true,"press_1_test",true)
    }
    @Test fun speechIsErrorSpecificAndNeverRepeatsTheSameRep() {
        val p=ShoulderSpeechPolicy()
        assertNull(p.next(live(1,ShoulderExtensionState.REFERENCE_EXTENSION),10000))
        assertEquals("incomplete_overhead_extension",p.next(live(2,ShoulderExtensionState.INCOMPLETE_EXTENSION),10000)?.kind)
        assertNull(p.next(live(2,ShoulderExtensionState.INCOMPLETE_EXTENSION),17000))
        assertNull(p.next(live(3,ShoulderExtensionState.UNKNOWN,17000),17000))
    }
    @Test fun speechUsesCooldownAndRejectsStaleEvents() {
        val p=ShoulderSpeechPolicy()
        assertNotNull(p.next(live(1,ShoulderExtensionState.INCOMPLETE_EXTENSION),10000))
        assertNull(p.next(live(2,ShoulderExtensionState.INCOMPLETE_EXTENSION,12000),12000))
        assertNotNull(p.next(live(3,ShoulderExtensionState.INCOMPLETE_EXTENSION,17000),17000))
        assertNull(p.next(live(4,ShoulderExtensionState.INCOMPLETE_EXTENSION,18000),24000))
    }
    @Test fun targetAnnouncementRetainsLastRepCorrection() {
        val cue=ShoulderSpeechPolicy().next(live(8,ShoulderExtensionState.INCOMPLETE_EXTENSION),10000)!!
        assertEquals("target_reached",cue.kind);assertTrue(cue.text.contains("straighten your arms further"))
    }
    @Test fun movementReviewRetainsBothArmsAndStoredResults() {
        val s=session();stream(listOf(150.0,110.0)).forEach(s::append)
        val record=s.finish("manual_finish")
        val review=ShoulderMovementReview.from(record)!!
        assertEquals("shoulder_press",review.exercise);assertEquals("both",review.arm)
        assertEquals(2,review.initialRep);assertTrue(review.reps[1].flagged)
        assertTrue(review.reps.all { it.upperArm==CurlIssueState.UNKNOWN })
        assertTrue(review.reps.all { rep -> rep.clip!!.frames.all { f ->
            setOf(11,12,13,14,15,16).all { id -> f.points.any { it.index==id } }
        } })
        val video=CurlVideoInfo("press_1_test.mp4",0,5000,360,640,20)
        val withVideo=ShoulderMovementReview.from(record.copy(video=video))!!
        assertTrue(withVideo.reps.all { it.clip!!.videoStartMs!=null })
        assertEquals("press_1_test.mp4",withVideo.videoFileName)
    }
}
