package com.repai.dataset.armcheck

import kotlin.math.abs
import kotlin.math.hypot

data class SquatMotionGuardInfo(
    val version: String="near_standing_motion_guard_v1",
    val nearStandingKneeDegrees: Double=140.0,
    val minimumHipLoweringThighLengths: Double=.15,
    val minimumBaselineSamples: Int=2,
    val minimumBottomSamples: Int=3,
    val neighbourhoodMs: Long=200,
    val maximumAnkleVerticalShiftThighLengths: Double=.25,
    val maximumAnkleHorizontalShiftThighLengths: Double=.5
)

data class SquatMotionEvidence(val reject: Boolean, val reason: String?,
    val hipLoweringThighLengths: Double?, val bottomKneeDegrees: Double?)

/** Count validation only: a supported near-standing shuffle is not a squat cycle.
 * This is deliberately separate from the depth verdict. Genuine partial squats
 * still count; uncertain evidence never silently discards a completed cycle.
 */
object SquatMotionGuard {
    val info=SquatMotionGuardInfo()
    const val REJECTION_REASON="near_standing_motion_not_confirmed_as_squat"

    private data class Sample(val time:Long,val hipY:Double,val ankleX:Double,
        val ankleY:Double,val thighLength:Double,val kneeDegrees:Double,val width:Int,val height:Int)

    fun evaluate(frames:List<SquatObservation>,motion:CurlCycleObservation,
        side:SquatSide,quality:SquatDepthInput):SquatMotionEvidence {
        fun uncertain()=SquatMotionEvidence(false,"motion_evidence_uncertain",null,null)
        if(motion.status!=CurlCycleObservationStatus.COMPLETED || !quality.eligible) return uncertain()
        val samples=frames.asSequence().filter {
            it.timestampMs in (motion.startMs-info.neighbourhoodMs)..motion.endMs &&
                (abs(it.timestampMs-motion.startMs)<=info.neighbourhoodMs ||
                    abs(it.timestampMs-motion.flexionPeakMs)<=info.neighbourhoodMs)
        }.mapNotNull { frame ->
            val leg=SquatGeometry.measure(frame,side)
            if(leg.issue!=null || leg.confidence<SquatCoachSettings.MINIMUM_JOINT_CONFIDENCE) return@mapNotNull null
            if(side.joints.any { id -> frame.landmarks.count { it.index==id }!=1 }) return@mapNotNull null
            val points=frame.landmarks.associateBy { it.index }
            val hip=points.getValue(side.joints[0]);val knee=points.getValue(side.joints[1]);val ankle=points.getValue(side.joints[2])
            val w=frame.geometry.processedWidth;val h=frame.geometry.processedHeight
            val length=hypot((hip.x!!-knee.x!!)*w,(hip.y!!-knee.y!!)*h)
            if(length<=1e-9) return@mapNotNull null
            Sample(frame.timestampMs,hip.y!!*h,ankle.x!!*w,ankle.y!!*h,length,leg.kneeDegrees!!,w,h)
        }.toList()
        val baseline=samples.filter { abs(it.time-motion.startMs)<=info.neighbourhoodMs }
        val bottom=samples.filter { it.time>=motion.startMs && abs(it.time-motion.flexionPeakMs)<=info.neighbourhoodMs }
        if(baseline.size<info.minimumBaselineSamples || bottom.size<info.minimumBottomSamples) return uncertain()
        if(samples.map { it.width to it.height }.distinct().size!=1 ||
            baseline.zipWithNext().any { (a,b) -> b.time<=a.time || b.time-a.time>200 } ||
            bottom.zipWithNext().any { (a,b) -> b.time<=a.time || b.time-a.time>200 }) return uncertain()
        fun median(values:List<Double>)=SquatBottomGeometry.median(values)
        val scale=median(baseline.map { it.thighLength })
        // A moving camera or displaced foot cannot establish a stationary-body comparison.
        if(abs(median(bottom.map { it.ankleY })-median(baseline.map { it.ankleY }))/scale>info.maximumAnkleVerticalShiftThighLengths ||
            abs(median(bottom.map { it.ankleX })-median(baseline.map { it.ankleX }))/scale>info.maximumAnkleHorizontalShiftThighLengths) return uncertain()
        val lowering=(median(bottom.map { it.hipY })-median(baseline.map { it.hipY }))/scale
        val knee=median(bottom.map { it.kneeDegrees })
        val reject=knee>=info.nearStandingKneeDegrees && lowering<info.minimumHipLoweringThighLengths
        return SquatMotionEvidence(reject,if(reject) REJECTION_REASON else null,lowering,knee)
    }
}
