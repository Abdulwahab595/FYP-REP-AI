package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import com.repai.dataset.rep.ShoulderPressMotionEvent
import com.repai.dataset.rep.ShoulderPressMotionStatus
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.exp

enum class ShoulderUnevenState { NO_UNEVEN_PRESS, UNEVEN_PRESS, UNKNOWN }
data class ShoulderUnevenScore(val state:ShoulderUnevenState,val errorScore:Double?,val reason:String)
data class ShoulderUnevenInput(val feature:Double?,val eligible:Boolean,val reasons:List<String>,
    val samples:Int,val maximumGapMs:Long)
data class ShoulderUnevenAssessment(val input:ShoulderUnevenInput,val result:ShoulderUnevenScore)
data class ShoulderUnevenModelInfo(val id:String,val assetSha256:String,
    val feature:String="elbow_asymmetry_p90_deg",val scoreMeaning:String="uncalibrated_error_score",
    val scope:String="Uneven press; same-performer recording-disjoint development evaluation; live transfer pending")
data class ShoulderUnevenParameters(val mean:Double,val scale:Double,val coefficient:Double,
    val intercept:Double,val lowerMargin:Double,val upperMargin:Double) {
    init {
        require(listOf(mean,scale,coefficient,intercept,lowerMargin,upperMargin).all { it.isFinite() })
        require(scale>0 && coefficient>0 && lowerMargin>0 && lowerMargin<.5 && upperMargin>.5 && upperMargin<1)
    }
}

class ShoulderUnevenModel private constructor(val info:ShoulderUnevenModelInfo,val parameters:ShoulderUnevenParameters) {
    companion object {
        const val ASSET="shoulder_uneven_model_v1.json"
        const val SHA256="c80be3d28dd31c9ae01b2216df49a0b12b313c7e711853bb32231f7f56088741"
        fun parse(bytes:ByteArray):ShoulderUnevenModel {
            val hash=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            require(hash==SHA256) { "Unexpected uneven-press model" }
            val root=JsonParser.parseString(bytes.toString(Charsets.UTF_8)).asJsonObject
            require(root["schema_version"].asString=="shoulder-uneven-model-v1")
            require(root["model_type"].asString=="standardized_binary_logistic_regression")
            require(root["feature_version"].asString=="bilateral-paired-angle-p90-difference-v1")
            require(root["view"].asString=="front")
            require(root.getAsJsonArray("feature_names").map { it.asString }==listOf("elbow_asymmetry_p90_deg"))
            require(root.getAsJsonArray("classes").map { it.asString }==listOf("no_uneven_press","uneven_press"))
            require(root["positive_class"].asString=="uneven_press")
            val quality=root.getAsJsonObject("feature_quality")
            require(quality["minimum_joint_confidence"].asDouble==.6 && quality["minimum_samples"].asInt==6)
            require(quality["maximum_gap_ms"].asInt==350 && quality["percentile"].asString=="linear")
            fun single(name:String)=root.getAsJsonArray(name).also { require(it.size()==1) }[0].asDouble
            return ShoulderUnevenModel(ShoulderUnevenModelInfo(root["model_id"].asString,hash),
                ShoulderUnevenParameters(single("means"),single("scales"),single("coefficients"),root["intercept"].asDouble,
                    root["uncertainty_score_lower"].asDouble,root["uncertainty_score_upper"].asDouble))
        }
    }
}

object ShoulderUnevenMath {
    fun assess(feature:Double?,eligible:Boolean,p:ShoulderUnevenParameters):ShoulderUnevenScore {
        if(!eligible || feature==null || !feature.isFinite() || feature !in 0.0..180.0)
            return ShoulderUnevenScore(ShoulderUnevenState.UNKNOWN,null,"measurement_unavailable")
        val logit=p.intercept+p.coefficient*((feature-p.mean)/p.scale)
        val score=if(logit>=0) 1/(1+exp(-logit)) else exp(logit)/(1+exp(logit))
        return when {
            score>=p.upperMargin -> ShoulderUnevenScore(ShoulderUnevenState.UNEVEN_PRESS,score,"uneven_press")
            score<=p.lowerMargin -> ShoulderUnevenScore(ShoulderUnevenState.NO_UNEVEN_PRESS,score,"no_uneven_press_observed")
            else -> ShoulderUnevenScore(ShoulderUnevenState.UNKNOWN,score,"model_margin_uncertain")
        }
    }
}

object ShoulderUnevenInputAdapter {
    fun extract(frames:List<ArmObservation>,event:ShoulderPressMotionEvent):ShoulderUnevenInput {
        fun bad(reason:String,size:Int=0,gap:Long=0)=ShoulderUnevenInput(null,false,listOf(reason),size,gap)
        if(event.status!=ShoulderPressMotionStatus.COMPLETED) return bad("cycle_not_completed")
        if(event.startMs<0 || event.endMs<=event.startMs) return bad("invalid_cycle_bounds")
        val window=frames.filter { it.timestampMs in event.startMs..event.endMs }
        if(window.isEmpty() || window.first().timestampMs!=event.startMs || window.last().timestampMs!=event.endMs)
            return bad("cycle_bounds_not_observed",window.size)
        if(window.zipWithNext().any { (a,b) -> b.timestampMs<=a.timestampMs }) return bad("invalid_observation_times",window.size)
        if(window.map { it.geometry.processedWidth to it.geometry.processedHeight }.distinct().size!=1)
            return bad("geometry_changed",window.size)
        val gap=window.zipWithNext().maxOfOrNull { (a,b) -> b.timestampMs-a.timestampMs } ?: 0
        if(window.size<6) return bad("fewer_than_six_model_measurements",window.size,gap)
        if(gap>350) return bad("model_measurement_gap",window.size,gap)
        val measurements=window.map(ShoulderPressGeometry::measure)
        if(measurements.any { it.issue!=null }) return bad("unreliable_cycle_measurements",window.size,gap)
        val values=measurements.map { abs(checkNotNull(it.leftElbow)-checkNotNull(it.rightElbow)) }
        return ShoulderUnevenInput(ShoulderExtensionMath.percentile90(values),true,emptyList(),window.size,gap)
    }
}
