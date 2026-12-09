package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot

data class SquatThighInput(val eligible: Boolean, val kneeMedian: Double?,
    val thighMedian: Double?, val supportTimesMs: List<Long>, val reason: String?)

/** Same reliable bottom samples used by the development-only Python experiment. */
object SquatBottomGeometry {
    fun extract(frames: List<SquatObservation>, motion: CurlCycleObservation,
        side: SquatSide, quality: SquatDepthInput): SquatThighInput {
        if (!quality.eligible) return SquatThighInput(false,null,null,emptyList(),"measurement_quality_uncertain")
        val knees=mutableListOf<Double>();val thighs=mutableListOf<Double>();val times=mutableListOf<Long>()
        for (frame in frames) {
            if (frame.timestampMs !in motion.startMs..motion.endMs ||
                abs(frame.timestampMs-motion.flexionPeakMs)>SquatCoachSettings.BOTTOM_NEIGHBOURHOOD_MS) continue
            val leg=SquatGeometry.measure(frame,side)
            if (leg.issue!=null || leg.confidence<SquatCoachSettings.MINIMUM_JOINT_CONFIDENCE) continue
            val p=frame.landmarks.associateBy { it.index }
            val hip=checkNotNull(p[side.joints[0]]);val knee=checkNotNull(p[side.joints[1]])
            val dx=(hip.x!!-knee.x!!)*frame.geometry.processedWidth
            val dy=(hip.y!!-knee.y!!)*frame.geometry.processedHeight
            val length=hypot(dx,dy)
            if (length<=1e-9) continue
            knees+=leg.kneeDegrees!!;thighs+=-dy/length;times+=frame.timestampMs
        }
        if (times.size<SquatCoachSettings.MINIMUM_RELIABLE_BOTTOM_SAMPLES)
            return SquatThighInput(false,null,null,times,"bottom_not_reliably_observed")
        return SquatThighInput(true,median(knees),median(thighs),times,null)
    }

    fun median(values: List<Double>): Double {
        require(values.isNotEmpty() && values.all { it.isFinite() })
        val sorted=values.sorted();val middle=sorted.size/2
        return if(sorted.size%2==0) (sorted[middle-1]+sorted[middle])/2 else sorted[middle]
    }
}

data class SquatReferenceModelInfo(val id: String, val assetSha256: String,
    val trainedHeadSourceSha256: String, val trainingReferenceCenter: Double,
    val trainingPeople: Int=1, val trainingWindows: Int=91,
    val mode: String="phone_validation_preview", val generalizationValidated: Boolean=false)

class SquatReferenceModel private constructor(val info: SquatReferenceModelInfo,
    val absolute: SquatDepthParameters, val relative: SquatDepthParameters,
    val maximumReferenceDifference: Double, val minimumEndpointKnee: Double,
    val trackingLossTimeoutMs: Long) {
    fun absoluteScore(value: Double?, eligible: Boolean)=assess(value,eligible,absolute,-1.0..1.0)
    fun relativeScore(value: Double?, eligible: Boolean)=assess(value,eligible,relative,-2.0..2.0)

    private fun assess(value: Double?, eligible: Boolean, p: SquatDepthParameters,
        domain: ClosedFloatingPointRange<Double>): SquatDepthScore {
        if(!eligible) return SquatDepthScore(SquatDepthState.UNKNOWN,null,"measurement_quality_uncertain")
        if(value==null || !value.isFinite() || value !in domain)
            return SquatDepthScore(SquatDepthState.UNKNOWN,null,"invalid_thigh_feature")
        val z=(value-p.mean)/p.scale*p.coefficient+p.intercept
        val score=if(z>=0) 1/(1+exp(-z)) else exp(z)/(1+exp(z))
        val state=when { score>=p.scoreMargin -> SquatDepthState.SHALLOW
            score<=1-p.scoreMargin -> SquatDepthState.REFERENCE_DEPTH
            else -> SquatDepthState.UNKNOWN }
        return SquatDepthScore(state,score,if(state==SquatDepthState.UNKNOWN) "model_margin_uncertain" else "reference_aligned_depth_category")
    }

    companion object {
        const val FEATURE="selected_leg_bottom_thigh_median_relative_to_two_reference_reps"
        const val ASSET="squat_reference_depth_v1.json"
        const val EXPECTED_SHA256="95c92bda4c5af3505bfd81eb18ad7454f48625f9a4b97b887c06a3472f10c72e"
        fun parse(bytes: ByteArray): SquatReferenceModel {
            val hash=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            require(hash==EXPECTED_SHA256) { "Unexpected reference-depth bundle" }
            val root=JsonParser.parseString(bytes.toString(Charsets.UTF_8)).asJsonObject
            require(root["schema"].asString=="squat-reference-depth-phone-v1" && root["feature"].asString==FEATURE)
            require(root["mode"].asString=="phone_validation_preview" && !root["new_person_validated"].asBoolean)
            fun parameters(name: String): SquatDepthParameters {
                val p=root.getAsJsonObject(name)
                return SquatDepthParameters(p["mean"].asDouble,p["scale"].asDouble,
                    p["coefficient"].asDouble,p["intercept"].asDouble,root["score_margin"].asDouble)
            }
            val reference=root.getAsJsonObject("reference")
            require(reference["accepted_reps_required"].asInt==2 && reference["working_reps_exclude_setup"].asBoolean)
            require(!reference["reference_checks_certify_technique"].asBoolean)
            val center=root["training_reference_center"].asDouble
            val a=parameters("absolute_thigh_parameters");val r=parameters("relative_parameters")
            require(abs(a.mean-center-r.mean)<1e-12 && a.scale==r.scale && a.coefficient==r.coefficient && a.intercept==r.intercept)
            return SquatReferenceModel(SquatReferenceModelInfo(root["id"].asString,hash,
                root["source_head_bundle_sha256"].asString,center),a,r,
                reference["maximum_feature_difference"].asDouble,reference["minimum_endpoint_knee_degrees"].asDouble,
                reference["lost_tracking_timeout_ms"].asLong)
        }
    }
}
