package com.repai.dataset.armcheck

import com.repai.dataset.rep.ShoulderPressMotionEvent
import com.repai.dataset.rep.ShoulderPressRepDetector

data class ShoulderPressMeasurement(val leftElbow:Double?,val rightElbow:Double?,
    val pressPosition:Boolean,val issue:String?)

/** Same physical-side and pixel-aspect geometry as the new training JSON. */
object ShoulderPressGeometry {
    fun measure(observation:ArmObservation):ShoulderPressMeasurement {
        fun bad(reason:String)=ShoulderPressMeasurement(null,null,false,reason)
        if(observation.geometry.processedWidth<=0 || observation.geometry.processedHeight<=0) return bad("invalid_image_geometry")
        val ids=listOf(11,12,13,14,15,16,23,24)
        val points=observation.landmarks.associateBy { it.index }
        for(i in ids) {
            if(observation.landmarks.count { it.index==i }!=1) return bad("missing_or_duplicate_press_landmarks")
            val p=points[i]?:return bad("missing_press_landmarks")
            if(listOf(p.x,p.y,p.visibility,p.presence).any { it==null || !it.isFinite() || it !in 0.0..1.0 })
                return bad("invalid_press_landmarks")
            if(p.z==null || !p.z.isFinite()) return bad("invalid_press_landmarks")
            if(minOf(p.visibility!!,p.presence!!)<.6) return bad("press_tracking_low")
        }
        val angles=ArmGeometry.angles(observation.landmarks,
            observation.geometry.processedWidth.toDouble(),observation.geometry.processedHeight.toDouble())
        if(listOf(angles.leftElbow,angles.rightElbow,angles.leftShoulder,angles.rightShoulder).any { it==null })
            return bad("degenerate_press_geometry")
        val forearmsUp=points.getValue(15).y!!<points.getValue(13).y!! && points.getValue(16).y!!<points.getValue(14).y!!
        return ShoulderPressMeasurement(angles.leftElbow,angles.rightElbow,
            forearmsUp && minOf(angles.leftShoulder!!,angles.rightShoulder!!)>=40,null)
    }
}

/** Reuses the existing shoulder detector through its explicit coaching extension. */
class ShoulderPressCounter {
    private val detector=ShoulderPressRepDetector()
    private var geometry:Pair<Int,Int>?=null
    private var lastTime:Long?=null
    private var finished=false
    val count:Int get()=detector.currentCount()
    val active:Boolean get()=detector.isRepActive()
    val armed:Boolean get()=detector.hasArmedInitialPosition()
    val issue:String? get()=detector.coachingIssue()
    fun advance(observation:ArmObservation):ShoulderPressMotionEvent? {
        check(!finished) { "Create a fresh counter for a new set." }
        if(observation.timestampMs<0 || (lastTime!=null && observation.timestampMs<=lastTime!!))
            return detector.processCoachingFrame(observation.timestampMs,null,null,false)
        lastTime=observation.timestampMs
        val measured=ShoulderPressGeometry.measure(observation)
        val size=observation.geometry.processedWidth to observation.geometry.processedHeight
        val changed=geometry!=null && geometry!=size
        geometry=size
        return detector.processCoachingFrame(observation.timestampMs,measured.leftElbow,measured.rightElbow,
            measured.pressPosition,if(changed) "frame_geometry_changed" else measured.issue)
    }
    fun finish():ShoulderPressMotionEvent? {
        if(finished) return null
        finished=true
        return detector.finishCoaching()
    }
}
