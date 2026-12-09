package com.repai.dataset.armcheck

import com.repai.dataset.rep.ShoulderPressMotionStatus
import com.repai.dataset.rep.ShoulderPressRepDetector
import org.junit.Assert.*
import org.junit.Test

class ShoulderPressCounterTest {
    private fun angle(t:Long,peak:Double,bottom:Double=70.0,returned:Double=bottom):Double = when {
        t<300 -> bottom
        t<1000 -> bottom+(peak-bottom)*(t-300)/700.0
        t<1100 -> peak
        t<1900 -> peak-(peak-returned)*(t-1100)/800.0
        else -> returned
    }
    private fun sequence(peaks:List<Double>,step:Long=67,firstBottom:Double=70.0,otherBottom:Double=firstBottom):ShoulderPressRepDetector {
        val counter=ShoulderPressRepDetector()
        for(time in 0L..peaks.size*2400L step step) {
            val rep=minOf((time/2400).toInt(),peaks.lastIndex)
            val within=if(time==peaks.size*2400L) 2400 else time%2400
            val lower=if(rep==0) firstBottom else otherBottom
            val value=angle(within,peaks[rep],lower,otherBottom)
            counter.processCoachingFrame(time,value,value,true)
        }
        return counter
    }

    @Test fun correctFullPressCountsOnce() {
        val c=sequence(listOf(155.0))
        assertEquals(1,c.currentCount());assertEquals(1,c.finalizeSession())
    }
    @Test fun incompletePressCountsWithoutHighExtension() {
        val c=sequence(listOf(110.0))
        assertEquals(1,c.currentCount())
    }
    @Test fun smallButDistinctIncompletePressCounts() {
        val c=sequence(listOf(95.0))
        assertEquals(1,c.currentCount())
    }
    @Test fun eightMixedPressesCountAtMultipleCadences() {
        for(step in listOf(33L,67L,133L)) {
            val c=sequence(listOf(150.0,110.0,95.0,150.0,105.0,150.0,110.0,150.0),step)
            assertEquals("step=$step",8,c.currentCount())
        }
    }
    @Test fun changingLowerPositionDoesNotMergeReps() {
        val c=sequence(List(8) { 150.0 },67,55.0,75.0)
        assertEquals(8,c.currentCount())
    }
    @Test fun standingAndSetupAreNotPresses() {
        val c=ShoulderPressRepDetector()
        for(t in 0L..3000L step 100) c.processCoachingFrame(t,180.0,180.0,false)
        for(t in 3100L..6000L step 100) c.processCoachingFrame(t,70.0,70.0,true)
        assertEquals(0,c.finalizeSession())
    }
    @Test fun smallHoldingNoiseIsNotARep() {
        val c=ShoulderPressRepDetector()
        for(t in 0L..6000L step 100) {
            val v=70.0+if(t%200==0L) 3 else -3
            c.processCoachingFrame(t,v,v,true)
        }
        assertEquals(0,c.finalizeSession())
    }
    @Test fun finishAtPeakNeverPromotesUnfinishedRep() {
        val c=ShoulderPressRepDetector()
        for(t in 0L..1400L step 100) {
            val v=if(t<=1000) angle(t,150.0) else 150.0
            c.processCoachingFrame(t,v,v,true)
        }
        assertEquals(0,c.currentCount())
        assertEquals(0,c.finalizeSession());assertEquals(0,c.finalizeSession())
    }
    @Test fun incompleteLoweringAtFinishIsNotCompleted() {
        val c=ShoulderPressRepDetector()
        for(t in 0L..1800L step 100) {
            val v=if(t<=1100) angle(t,150.0) else 120.0
            c.processCoachingFrame(t,v,v,true)
        }
        assertEquals(0,c.finalizeSession())
    }
    @Test fun trackingGapInterruptsInsteadOfJoiningMotion() {
        val c=ShoulderPressRepDetector()
        for(t in 0L..1000L step 100) {
            val v=angle(t,150.0);c.processCoachingFrame(t,v,v,true)
        }
        val event=c.processCoachingFrame(2000,70.0,70.0,true)
        assertEquals(ShoulderPressMotionStatus.INTERRUPTED,event?.status)
        assertEquals(0,c.finalizeSession())
    }
    @Test fun badTrackingCannotConfirmAnArmLoweringExit() {
        val c=ShoulderPressRepDetector()
        for(t in 0L..1500L step 100) {
            val v=angle(t,150.0);c.processCoachingFrame(t,v,v,true)
        }
        val event=c.processCoachingFrame(1600,70.0,70.0,false,"wrist_hidden")
        assertEquals(ShoulderPressMotionStatus.INTERRUPTED,event?.status)
        assertEquals(0,c.finalizeSession())
    }
    @Test fun duplicateAndBackwardTimesDoNotAdvanceSignal() {
        val c=ShoulderPressRepDetector()
        for(t in 0L..2400L step 100) {
            val v=angle(t,150.0)
            c.processCoachingFrame(t,v,v,true)
            c.processCoachingFrame(t,180.0,180.0,true)
            c.processCoachingFrame(t-1,0.0,0.0,true)
        }
        assertEquals(1,c.finalizeSession())
    }
    @Test fun legacyAndCoachingStreamsCannotBeMixed() {
        val c=ShoulderPressRepDetector()
        c.processCoachingFrame(0,70.0,70.0,true)
        try { c.processFrame("down",-1.0,70.0,70.0);fail("Mixed inputs accepted") }
        catch(expected:IllegalStateException) { }
        c.reset()
        c.processFrame("down",-1.0,70.0,70.0)
        try { c.processCoachingFrame(0,70.0,70.0,true);fail("Mixed inputs accepted") }
        catch(expected:IllegalStateException) { }
    }
    @Test fun longPrePressHoldIsExcludedFromCycleStart() {
        val c=ShoulderPressRepDetector()
        for(t in 0L..5000L step 100) c.processCoachingFrame(t,70.0,70.0,true)
        val completed=mutableListOf<com.repai.dataset.rep.ShoulderPressMotionEvent>()
        for(t in 5100L..7500L step 100) {
            val v=angle(t-5100,150.0)
            c.processCoachingFrame(t,v,v,true)?.let { if(it.status==ShoulderPressMotionStatus.COMPLETED) completed+=it }
        }
        assertEquals(1,c.currentCount());assertEquals(1,completed.size)
        assertTrue(completed.single().startMs>=5000)
        assertEquals(((completed.single().confirmedAtMs-completed.single().startMs)/100+1).toInt(),completed.single().sampleCount)
    }
    @Test fun trimmingNearFloorFramesDoesNotShrinkObservedTravel() {
        // The recent feature-window start can be a few degrees above the true
        // lower observation. Count travel from that observation, not its time trim.
        val c=sequence(listOf(92.0),33)
        assertEquals(1,c.currentCount())
    }
    @Test fun movementBelowMinimumTravelStillDoesNotCount() {
        val c=sequence(listOf(89.0),33)
        assertEquals(0,c.finalizeSession())
    }
    private fun geometryFrame():ArmObservation {
        val points=(0..32).map { LandmarkSample(it,.5,.5,0.0,.99,.99) }.toMutableList()
        for((id,xy) in mapOf(11 to (140.0 to 180.0),13 to (80.0 to 240.0),15 to (140.0 to 300.0),
            12 to (220.0 to 180.0),14 to (280.0 to 240.0),16 to (220.0 to 300.0),
            23 to (140.0 to 420.0),24 to (220.0 to 420.0)))
            points[id]=LandmarkSample(id,xy.first/360,xy.second/640,0.0,.99,.99)
        return ArmObservation(0,0,0,FrameGeometry(360,640,0,360,640),points,
            ArmGeometry.angles(points),ArmGeometry.angles(points,360.0,640.0))
    }
    @Test fun portraitGeometryMatchesTrainingAngleDefinition() {
        val m=ShoulderPressGeometry.measure(geometryFrame())
        assertNull(m.issue);assertEquals(90.0,m.leftElbow!!,1e-10);assertEquals(90.0,m.rightElbow!!,1e-10)
    }
    @Test fun hiddenRightWristCannotBeReplacedByVisibleLeft() {
        val frame=geometryFrame()
        val points=frame.landmarks.map { if(it.index==16) it.copy(visibility=.1) else it }
        val m=ShoulderPressGeometry.measure(frame.copy(landmarks=points))
        assertEquals("press_tracking_low",m.issue);assertNull(m.rightElbow)
    }
    @Test fun nonfiniteDepthMetadataIsRejectedLikeTrainingInput() {
        val frame=geometryFrame()
        val points=frame.landmarks.map { if(it.index==15) it.copy(z=Double.NaN) else it }
        assertEquals("invalid_press_landmarks",ShoulderPressGeometry.measure(frame.copy(landmarks=points)).issue)
    }
}
