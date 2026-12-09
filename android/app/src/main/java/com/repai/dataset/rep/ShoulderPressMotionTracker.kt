package com.repai.dataset.rep

import kotlin.math.abs
import kotlin.math.exp

/** Motion signal settings, not correct-form thresholds or learned parameters. */
data class ShoulderPressMotionConfig(
    val initialBentZoneDegrees:Double=105.0,
    val initialObservationMs:Long=120,
    val departureDegrees:Double=10.0,
    val minimumTravelDegrees:Double=20.0,
    val reversalDegrees:Double=8.0,
    val directionConfirmationMs:Long=80,
    val returnToleranceDegrees:Double=12.0,
    val returnConfirmationMs:Long=80,
    val minimumCycleMs:Long=600,
    val maximumCycleMs:Long=12000,
    val maximumGapMs:Long=400,
    val smoothingTimeConstantMs:Double=70.0,
    val maximumAngularSpeed:Double=720.0
) {
    init {
        require(initialBentZoneDegrees in 1.0..179.0)
        require(listOf(departureDegrees,minimumTravelDegrees,reversalDegrees,returnToleranceDegrees,
            smoothingTimeConstantMs,maximumAngularSpeed).all { it.isFinite() && it>0 })
        require(reversalDegrees<minimumTravelDegrees && departureDegrees<minimumTravelDegrees)
        require(listOf(initialObservationMs,directionConfirmationMs,returnConfirmationMs,minimumCycleMs,maximumGapMs).all { it>0 })
        require(maximumCycleMs>minimumCycleMs)
    }
}

enum class ShoulderPressMotionStatus { COMPLETED, INTERRUPTED, INCOMPLETE }
data class ShoulderPressMotionEvent(
    val status:ShoulderPressMotionStatus,val reason:String,
    val startMs:Long,val peakMs:Long,val endMs:Long,val confirmedAtMs:Long,
    /** Actual observed lower anchor; the feature window may start later during a hold. */
    val lowerAnchorMs:Long,
    val lowerAngle:Double,val peakAngle:Double,val returnAngle:Double?,
    /** Accepted supporting observations through confirmation, not model inputs. */
    val sampleCount:Int
)

/**
 * Timestamped extension of the earlier shoulder detector's bent-start -> rise ->
 * peak/reversal -> bent-return sequence. It never requires a full-extension angle.
 * Supply raw, pixel-aspect-correct mean elbow angles and independently verified
 * press-position context. Form scoring remains separate. Stop never creates a rep.
 */
class ShoulderPressMotionTracker(val config:ShoulderPressMotionConfig=ShoulderPressMotionConfig()) {
    private data class Sample(val time:Long,val angle:Double,val sequence:Long)
    private enum class Phase { WAITING, LIFTING, LOWERING, FINISHED }
    private var phase=Phase.WAITING
    private var previousTime:Long?=null
    private var previousRaw:Double?=null
    private var filtered:Double?=null
    private var lastGood:Sample?=null
    private var low:Sample?=null
    private var lowerFloor:Sample?=null
    private var sampleSequence=0L
    private var readySince:Long?=null
    private var readySamples=0
    private var start:Sample?=null
    private var origin:Sample?=null
    private var peak:Sample?=null
    private var directionSince:Long?=null
    private var returnedSince:Long?=null
    private var returnedSamples=0
    private var returnMinimum:Sample?=null
    private var returnRiseSince:Long?=null
    var count:Int=0
        private set
    var lastIssue:String?=null
        private set
    val isActive:Boolean get()=phase==Phase.LIFTING || phase==Phase.LOWERING
    val isArmed:Boolean get()=isActive || (readySince!=null && readySamples>=2 &&
        (lastGood?.time?:0)-(readySince?:0)>=config.initialObservationMs)

    private fun event(status:ShoulderPressMotionStatus,reason:String,end:Sample?,at:Long):ShoulderPressMotionEvent? {
        val a=start?:return null;val b=peak?:a;val lower=origin?:a
        return ShoulderPressMotionEvent(status,reason,a.time,b.time,end?.time?:at,at,
            lower.time,lower.angle,b.angle,end?.angle,((lastGood?.sequence?:a.sequence)-a.sequence+1).toInt())
    }

    private fun clearSignal() {
        phase=Phase.WAITING;previousRaw=null;filtered=null;lastGood=null;low=null
        readySince=null;readySamples=0;start=null;origin=null;peak=null;directionSince=null
        returnedSince=null;returnedSamples=0;lowerFloor=null;sampleSequence=0
        returnMinimum=null;returnRiseSince=null
    }

    private fun complete(sample:Sample,at:Long,reason:String):ShoulderPressMotionEvent {
        val result=event(ShoulderPressMotionStatus.COMPLETED,reason,sample,at)!!
        count++
        phase=Phase.WAITING;low=sample;lowerFloor=sample;start=null;origin=null;peak=null;directionSince=null
        returnedSince=null;returnedSamples=0
        returnMinimum=null;returnRiseSince=null
        readySince=sample.time;readySamples=1
        return result
    }

    fun advance(timeMs:Long,rawMeanElbowDegrees:Double?,pressPosition:Boolean,qualityIssue:String?=null):ShoulderPressMotionEvent? {
        check(phase!=Phase.FINISHED) { "Start a fresh tracker after Finish." }
        val before=previousTime
        if(timeMs<0 || (before!=null && timeMs<=before)) {
            lastIssue="non_increasing_timestamp";return null
        }
        val gap=before?.let { timeMs-it }?:0L
        previousTime=timeMs
        val issue=qualityIssue?:when {
            rawMeanElbowDegrees==null || !rawMeanElbowDegrees.isFinite() || rawMeanElbowDegrees !in 0.0..180.0 -> "invalid_elbow_angles"
            before!=null && gap>config.maximumGapMs -> "tracking_gap"
            else -> null
        }
        if(issue!=null) {
            val result=event(ShoulderPressMotionStatus.INTERRUPTED,issue,lastGood,timeMs)
            clearSignal();lastIssue=issue;return result
        }
        if(!pressPosition) {
            // A genuine visible return followed by lowering the arms can confirm
            // the last rep. Missing tracking cannot use this posture-exit path.
            val last=lastGood
            val mayComplete=isActive && last!=null &&
                start!=null && peak!=null && last.time-start!!.time>=config.minimumCycleMs &&
                peak!!.time<last.time && peak!!.angle-origin!!.angle>=config.minimumTravelDegrees &&
                last.angle<=origin!!.angle+config.returnToleranceDegrees &&
                peak!!.angle-last.angle>=config.minimumTravelDegrees
            val result=if(mayComplete) complete(last!!,timeMs,"observed_return_then_arms_lowered")
                else event(ShoulderPressMotionStatus.INTERRUPTED,"left_press_position",last,timeMs)
            clearSignal();lastIssue="arms_not_in_press_position";return result
        }
        val raw=rawMeanElbowDegrees!!
        if(previousRaw!=null && gap>0 && abs(raw-previousRaw!!)*1000/gap>config.maximumAngularSpeed) {
            val result=event(ShoulderPressMotionStatus.INTERRUPTED,"implausible_angle_jump",lastGood,timeMs)
            clearSignal();lastIssue="implausible_angle_jump";return result
        }
        lastIssue=null
        val angle=filtered?.let { it+(1-exp(-gap/config.smoothingTimeConstantMs))*(raw-it) }?:raw
        previousRaw=raw;filtered=angle
        val current=Sample(timeMs,angle,++sampleSequence);lastGood=current
        if(isActive) {
            if(timeMs-start!!.time>config.maximumCycleMs) {
                val result=event(ShoulderPressMotionStatus.INCOMPLETE,"cycle_timeout",current,timeMs)
                clearSignal();lastIssue="cycle_timeout";return result
            }
        }
        if(phase==Phase.WAITING) {
            if(low==null) {
                if(angle<=config.initialBentZoneDegrees) {
                    low=current;lowerFloor=current;readySince=timeMs;readySamples=1
                }
                return null
            }
            readySamples++
            if(angle<lowerFloor!!.angle) { lowerFloor=current;low=current }
            // Keep the latest observed point close to the established lower
            // position, without walking the baseline up a slow upward press.
            if(angle<=lowerFloor!!.angle+3.0) low=current
            if(isArmed && angle-lowerFloor!!.angle>=config.departureDegrees) {
                // Preserve the observed amplitude anchor separately from the
                // recent near-floor sample used to trim a pre-press hold.
                start=low;origin=lowerFloor;peak=current;phase=Phase.LIFTING
                directionSince=null;returnedSince=null;returnedSamples=0
                returnMinimum=null;returnRiseSince=null
            }
            return null
        }
        if(phase==Phase.LIFTING) {
            if(angle>=peak!!.angle) {
                peak=current;directionSince=null
            }
            val travel=peak!!.angle-origin!!.angle
            if(travel>=config.minimumTravelDegrees && peak!!.angle-angle>=config.reversalDegrees) {
                if(directionSince==null) directionSince=timeMs
                if(timeMs-directionSince!!>=config.directionConfirmationMs) {
                    phase=Phase.LOWERING;returnMinimum=current;returnRiseSince=null
                }
            } else directionSince=null
            if(phase==Phase.LIFTING) {
                if(travel<config.minimumTravelDegrees && angle<=origin!!.angle+3 && timeMs-start!!.time>=400) {
                    val result=event(ShoulderPressMotionStatus.INCOMPLETE,"movement_too_small",current,timeMs)
                    clearSignal();return result
                }
                return null
            }
        }
        if(phase==Phase.LOWERING) {
            if(returnMinimum==null || angle<=returnMinimum!!.angle) {
                returnMinimum=current;returnRiseSince=null
            }
            val atReturn=angle<=origin!!.angle+config.returnToleranceDegrees &&
                peak!!.angle-angle>=config.minimumTravelDegrees
            if(atReturn) {
                if(returnedSince==null) { returnedSince=timeMs;returnedSamples=0 }
                returnedSamples++
                if(timeMs-start!!.time>=config.minimumCycleMs && returnedSamples>=2 &&
                    timeMs-returnedSince!!>=config.returnConfirmationMs)
                    return complete(current,timeMs,"observed_bent_return")
            } else { returnedSince=null;returnedSamples=0 }
            // As in the project's existing cycle observer, an observed descent
            // and sustained new rise can confirm a different lower endpoint.
            val lower=returnMinimum!!
            val returnTravel=peak!!.angle-lower.angle
            val sufficientDescent=returnTravel>=maxOf(config.minimumTravelDegrees,
                .60*(peak!!.angle-origin!!.angle))
            if(sufficientDescent && lower.time-start!!.time>=config.minimumCycleMs &&
                angle-lower.angle>=config.departureDegrees) {
                if(returnRiseSince==null) returnRiseSince=timeMs
                if(timeMs-returnRiseSince!!>=config.directionConfirmationMs) {
                    val result=complete(lower,timeMs,"observed_return_reversal")
                    start=lower;origin=lower;peak=current;phase=Phase.LIFTING
                    low=lower;lowerFloor=lower;readySince=lower.time;readySamples=2
                    return result
                }
            } else returnRiseSince=null
            if(!sufficientDescent && angle>peak!!.angle+config.reversalDegrees) {
                val result=event(ShoulderPressMotionStatus.INCOMPLETE,"return_not_observed",current,timeMs)
                clearSignal();return result
            }
        }
        return null
    }

    fun finish():ShoulderPressMotionEvent? {
        if(phase==Phase.FINISHED) return null
        val result=event(ShoulderPressMotionStatus.INCOMPLETE,"finished_before_confirmed_return",lastGood,previousTime?:0)
        clearSignal();phase=Phase.FINISHED
        return result
    }
}
