package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import com.repai.dataset.rep.ShoulderPressMotionEvent
import com.repai.dataset.rep.ShoulderPressMotionStatus
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

class ShoulderUnevenTest {
    private fun resource(name:String)=checkNotNull(javaClass.getResourceAsStream("/$name")).use { it.readBytes() }
    private fun model()=ShoulderUnevenModel.parse(resource(ShoulderUnevenModel.ASSET))
    private fun extension()=ShoulderExtensionModel.parse(resource(ShoulderExtensionModel.ASSET))
    private fun frame(t:Long,left:Double,right:Double):ArmObservation {
        val points=(0..32).map { LandmarkSample(it,.5,.5,0.0,.99,.99) }.toMutableList()
        fun put(id:Int,x:Double,y:Double) { points[id]=LandmarkSample(id,x/360,y/640,0.0,.99,.99) }
        for((shoulder,elbow,wrist,hip,sign) in listOf(listOf(11,13,15,23,-1),listOf(12,14,16,24,1))) {
            val angle=if(sign<0) left else right
            val x=180+sign*54.0;val ex=x+sign*60;val a=Math.toRadians(180-angle)
            put(shoulder,x,220.0);put(elbow,ex,220.0)
            put(wrist,ex+sign*60*cos(a),220-60*sin(a));put(hip,x,400.0)
        }
        put(0,180.0,120.0)
        return ArmObservation(t,t*1_000_000,t,FrameGeometry(360,640,0,360,640),points,
            ArmGeometry.angles(points),ArmGeometry.angles(points,360.0,640.0))
    }
    private fun event()=ShoulderPressMotionEvent(ShoulderPressMotionStatus.COMPLETED,"test",0,300,600,600,0,70.0,150.0,70.0,7)
    private fun rows()=(0L..600L step 100).map { frame(it,150.0,105.0) }
    private fun stream(peaks:List<Pair<Double,Double>>):List<ArmObservation> = (0L..peaks.size*2400L step 100).map { t ->
        val n=minOf((t/2400).toInt(),peaks.lastIndex);val p=t%2400
        fun angle(peak:Double)=when {
            p<300 -> 70.0
            p<1000 -> 70+(peak-70)*(p-300)/700.0
            p<1100 -> peak
            p<1900 -> peak-(peak-70)*(p-1100)/800.0
            else -> 70.0
        }
        frame(t,angle(peaks[n].first),angle(peaks[n].second))
    }
    private fun session(ext:ShoulderExtensionModel?=extension(),uneven:ShoulderUnevenModel?=model(),view:Boolean=true)=
        ShoulderCoachSession("press_1_uneven",1,emptyMap(),view,ext,null,
            unevenModel=uneven,unevenCheckEnabled=true)
    private fun saved(ext:ShoulderExtensionState,uneven:ShoulderUnevenState?,number:Int=1)=ShoulderCoachRep(number,event(),
        ShoulderExtensionInput(null,false,listOf("saved"),0,0),ShoulderExtensionScore(ext,null,"saved_final"),
        uneven?.let { ShoulderUnevenAssessment(ShoulderUnevenInput(null,false,listOf("saved"),0,0),
            ShoulderUnevenScore(it,null,"saved_final")) })
    private fun live(rep:ShoulderCoachRep,received:Long=10000)=ShoulderCoachLive(true,rep.number,true,false,null,rep,
        received,1000,true,"press_1_uneven",true,true)

    @Test fun pinnedAssetAndEveryExportedScoreMatchPython() {
        val fixtures=JsonParser.parseString(resource("shoulder-uneven-scoring-fixtures.json").toString(Charsets.UTF_8)).asJsonObject
        assertEquals(ShoulderUnevenModel.SHA256,fixtures["model_sha256"].asString)
        val p=model().parameters;val rows=fixtures.getAsJsonArray("fixtures")
        assertEquals(211,rows.size())
        for(row in rows) {
            val r=row.asJsonObject;val result=ShoulderUnevenMath.assess(r["feature"].asDouble,true,p)
            assertEquals(r["expected_score"].asDouble,result.errorScore!!,1e-12)
            assertEquals(r["expected_state"].asString,result.state.name)
        }
        assertThrows(IllegalArgumentException::class.java) { ShoulderUnevenModel.parse(resource(ShoulderUnevenModel.ASSET)+byteArrayOf(32)) }
    }
    @Test fun uncertaintyBoundariesAndInvalidInputsCannotBecomeClearResults() {
        val lower=exp(-1.0)/(1+exp(-1.0));val upper=1/(1+exp(-1.0))
        val p=ShoulderUnevenParameters(90.0,1.0,1.0,0.0,lower,upper)
        assertEquals(ShoulderUnevenState.NO_UNEVEN_PRESS,ShoulderUnevenMath.assess(89.0,true,p).state)
        assertEquals(ShoulderUnevenState.UNKNOWN,ShoulderUnevenMath.assess(90.0,true,p).state)
        assertEquals(ShoulderUnevenState.UNEVEN_PRESS,ShoulderUnevenMath.assess(91.0,true,p).state)
        for(value in listOf(null,Double.NaN,Double.POSITIVE_INFINITY,-1.0,181.0)) {
            val result=ShoulderUnevenMath.assess(value,true,p)
            assertEquals(ShoulderUnevenState.UNKNOWN,result.state);assertNull(result.errorScore)
        }
        assertNull(ShoulderUnevenMath.assess(45.0,false,p).errorScore)
    }
    @Test fun pairedGeometryUsesBothArmsAndIsInvariantToResizeAndMirroring() {
        val input=ShoulderUnevenInputAdapter.extract(rows(),event())
        assertTrue(input.eligible);assertEquals(45.0,input.feature!!,1e-10)
        val larger=rows().map { it.copy(geometry=FrameGeometry(720,1280,0,720,1280)) }
        assertEquals(input.feature!!,ShoulderUnevenInputAdapter.extract(larger,event()).feature!!,1e-10)
        val mirror=rows().map { row ->
            val swap=mapOf(11 to 12,12 to 11,13 to 14,14 to 13,15 to 16,16 to 15,23 to 24,24 to 23)
            row.copy(landmarks=row.landmarks.map { p -> p.copy(index=swap[p.index] ?: p.index,x=1-p.x!!) })
        }
        assertEquals(input.feature!!,ShoulderUnevenInputAdapter.extract(mirror,event()).feature!!,1e-10)
        assertEquals(0.0,ShoulderUnevenInputAdapter.extract(rows().map { frame(it.timestampMs,110.0,110.0) },event()).feature!!,1e-10)
    }
    @Test fun poorTrackingMissingBoundsAndTimeOrGeometryFailuresRemainUnavailable() {
        val hidden=rows().toMutableList()
        hidden[3]=hidden[3].copy(landmarks=hidden[3].landmarks.map { if(it.index==16) it.copy(visibility=.1) else it })
        val repeats=rows().toMutableList();repeats[3]=repeats[3].copy(timestampMs=200)
        val changed=rows().toMutableList();changed[3]=changed[3].copy(geometry=FrameGeometry(640,360,0,640,360))
        val cases=listOf(hidden,repeats,changed,rows().drop(1),rows().dropLast(1),listOf(rows().first(),rows().last()),
            listOf(0L,20,40,60,80,600).map { frame(it,150.0,105.0) })
        for(rows in cases) {
            val input=ShoulderUnevenInputAdapter.extract(rows,event())
            assertFalse(input.eligible);assertNull(input.feature)
        }
        assertEquals(listOf("cycle_not_completed"),ShoulderUnevenInputAdapter.extract(rows(),event().copy(status=ShoulderPressMotionStatus.INCOMPLETE)).reasons)
        assertEquals(listOf("invalid_cycle_bounds"),ShoulderUnevenInputAdapter.extract(rows(),event().copy(startMs=-1)).reasons)
    }
    @Test fun newSessionAddsIndependentResultsWithoutChangingOldExtensionOrCounting() {
        val frames=stream(listOf(150.0 to 150.0,110.0 to 110.0,150.0 to 90.0))
        val current=session();val old=ShoulderCoachSession("press_1_old",1,emptyMap(),true,extension(),null)
        frames.forEach { current.append(it);old.append(it) }
        val new=current.finish("manual_finish");val previous=old.finish("manual_finish")
        assertEquals(3,new.detectedReps);assertEquals(previous.observations,new.observations)
        assertEquals(previous.reps.map { it.result },new.reps.map { it.result })
        assertEquals(listOf(ShoulderUnevenState.NO_UNEVEN_PRESS,ShoulderUnevenState.NO_UNEVEN_PRESS,
            ShoulderUnevenState.UNEVEN_PRESS),new.reps.map { it.uneven!!.result.state })
        assertEquals(ShoulderExtensionState.INCOMPLETE_EXTENSION,new.reps[1].result.state)
        assertEquals(ShoulderExtensionState.INCOMPLETE_EXTENSION,new.reps[2].result.state)
        assertEquals("shoulder-coach-v2",new.schemaVersion)
        assertEquals(ShoulderUnevenModel.SHA256,new.unevenModel!!.assetSha256)
        assertEquals(new,ShoulderCoachJson.decode(ShoulderCoachJson.encode(new)))
        assertEquals("shoulder-coach-v1",previous.schemaVersion)
        assertNull(ShoulderCoachJson.decode(ShoulderCoachJson.encode(previous)).reps.first().uneven)
    }
    @Test fun eitherModelCanFailIndependentlyWithoutSuppressingOtherResults() {
        val frames=stream(listOf(110.0 to 110.0))
        val missingUneven=session(uneven=null);val missingExtension=session(ext=null)
        val wrongView=session(view=false)
        frames.forEach { missingUneven.append(it);missingExtension.append(it);wrongView.append(it) }
        assertEquals(ShoulderExtensionState.INCOMPLETE_EXTENSION,missingUneven.finish("finish").reps.single().result.state)
        assertEquals("model_unavailable",missingUneven.finish("finish").reps.single().uneven!!.result.reason)
        assertEquals(ShoulderExtensionState.UNKNOWN,missingExtension.finish("finish").reps.single().result.state)
        assertEquals(ShoulderUnevenState.NO_UNEVEN_PRESS,missingExtension.finish("finish").reps.single().uneven!!.result.state)
        val unconfirmed=wrongView.finish("finish").reps.single()
        assertEquals("front_view_not_confirmed",unconfirmed.result.reason)
        assertEquals("front_view_not_confirmed",unconfirmed.uneven!!.result.reason)
    }
    @Test fun reachingTargetFreezesBothChecksAndFinishCannotCreateExtraReps() {
        val current=session();val frames=stream(List(9) {150.0 to 90.0});frames.forEach(current::append)
        val record=current.finish("finish")
        assertEquals(8,record.detectedReps);assertEquals(frames.size,record.frames.size)
        assertEquals(8,record.reps.count { it.uneven!=null });assertNotNull(record.assessmentClosedAtMs)
        assertSame(record,current.finish("again"))
    }
    @Test fun versionTwoRejectsMissingAssessmentWhileVersionOneNeverRescores() {
        val current=session();stream(listOf(150.0 to 150.0)).forEach(current::append)
        val record=current.finish("finish")
        val invalid=ShoulderCoachJson.encode(record.copy(reps=record.reps.map { it.copy(uneven=null) }))
        assertThrows(IllegalArgumentException::class.java) { ShoulderCoachJson.decode(invalid) }
        val previous=record.copy(schemaVersion="shoulder-coach-v1",unevenModel=null,reps=record.reps.map { it.copy(uneven=null) })
        val oldJson=JsonParser.parseString(ShoulderCoachJson.encode(previous)).asJsonObject
        oldJson.remove("uneven_model");oldJson.remove("uneven_model_load_issue")
        oldJson.getAsJsonArray("reps").forEach { it.asJsonObject.remove("uneven") }
        val restored=ShoulderCoachJson.decode(oldJson.toString())
        assertNull(restored.reps.single().uneven)
        assertTrue(CoachSetSummary.from(restored).notes.any { it.contains("Uneven press was not checked") })
        assertNull(ShoulderMovementReview.from(restored)!!.reps.single().unevenPress)
    }
    @Test fun speechSeparatesUnevenAndCombinedAndDoesNotCorrectUnknown() {
        val uneven=saved(ShoulderExtensionState.REFERENCE_EXTENSION,ShoulderUnevenState.UNEVEN_PRESS)
        val cue=ShoulderSpeechPolicy().next(live(uneven),10000)!!
        assertEquals("uneven_press",cue.kind);assertEquals(CoachCorrectionText.SHOULDER_UNEVEN,cue.text)
        val both=saved(ShoulderExtensionState.INCOMPLETE_EXTENSION,ShoulderUnevenState.UNEVEN_PRESS)
        assertEquals(CoachCorrectionText.SHOULDER_BOTH,ShoulderSpeechPolicy().next(live(both),10000)!!.text)
        assertNull(ShoulderSpeechPolicy().next(live(saved(ShoulderExtensionState.UNKNOWN,ShoulderUnevenState.UNKNOWN)),10000))
        assertEquals("uneven_press",ShoulderSpeechPolicy().next(live(uneven.copy(result=ShoulderExtensionScore(ShoulderExtensionState.UNKNOWN,null,"uncertain"))),10000)!!.kind)
    }
    @Test fun newCorrectionsRespectSharedCooldownFreshnessAndPerRepConsumption() {
        val rep=saved(ShoulderExtensionState.REFERENCE_EXTENSION,ShoulderUnevenState.UNEVEN_PRESS)
        val policy=ShoulderSpeechPolicy()
        assertNotNull(policy.next(live(rep),10000))
        assertNull(policy.next(live(rep.copy(number=2),12000),12000))
        assertNull(policy.next(live(rep.copy(number=2),18000),18000))
        assertNotNull(policy.next(live(rep.copy(number=3),18000),18000))
        assertNull(policy.next(live(rep.copy(number=4),19000),22001))
        assertNull(policy.next(live(rep.copy(number=4),23000),23000))
    }
    @Test fun targetAnnouncementRetainsNewIssueIncludingBothAndUncertainty() {
        fun cue(ext:ShoulderExtensionState,uneven:ShoulderUnevenState)=ShoulderSpeechPolicy().next(live(saved(ext,uneven,8)),10000)!!
        assertEquals(CoachCorrectionText.SHOULDER_UNEVEN_TARGET,cue(ShoulderExtensionState.REFERENCE_EXTENSION,ShoulderUnevenState.UNEVEN_PRESS).text)
        assertEquals(CoachCorrectionText.SHOULDER_BOTH_TARGET,cue(ShoulderExtensionState.INCOMPLETE_EXTENSION,ShoulderUnevenState.UNEVEN_PRESS).text)
        assertEquals("Eight reps reached. Tap Finish.",cue(ShoulderExtensionState.UNKNOWN,ShoulderUnevenState.UNKNOWN).text)
    }
    @Test fun summaryAndReviewUseSeparateSavedStatesAndAffectedRepNumbers() {
        val current=session();stream(listOf(150.0 to 150.0,150.0 to 90.0,110.0 to 110.0)).forEach(current::append)
        val original=current.finish("finish")
        // Presentation must use final saved states, even with deliberately unavailable inputs.
        val reps=listOf(saved(ShoulderExtensionState.REFERENCE_EXTENSION,ShoulderUnevenState.NO_UNEVEN_PRESS),
            saved(ShoulderExtensionState.UNKNOWN,ShoulderUnevenState.UNEVEN_PRESS,2),
            saved(ShoulderExtensionState.INCOMPLETE_EXTENSION,ShoulderUnevenState.UNKNOWN,3))
        val record=original.copy(reps=reps)
        val summary=CoachSetSummary.from(record)
        assertEquals(listOf(3),summary.checks[0].attentionReps)
        assertEquals(listOf(2),summary.checks[1].attentionReps)
        assertEquals(listOf(2,2),summary.checks.map { it.assessed })
        assertEquals(listOf(1,1),summary.checks.map { it.unknown })
        assertEquals(CoachCorrectionText.SHOULDER_BOTH,summary.nextSet)
        val review=ShoulderMovementReview.from(record)!!
        assertEquals(2,review.initialRep)
        assertEquals(CurlIssueState.PRESENT,review.reps[1].unevenPress)
        assertEquals(CurlIssueState.UNKNOWN,review.reps[1].straightening)
        assertEquals(CoachCorrectionText.SHOULDER_UNEVEN,review.reps[1].correction)
        assertTrue(review.reps[1].flagged)
        assertTrue(review.reps.all { it.upperArm==CurlIssueState.UNKNOWN })
    }
}
