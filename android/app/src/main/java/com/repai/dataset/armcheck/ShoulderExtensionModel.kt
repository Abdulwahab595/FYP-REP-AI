package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import com.repai.dataset.rep.ShoulderPressMotionEvent
import com.repai.dataset.rep.ShoulderPressMotionStatus
import java.security.MessageDigest
import kotlin.math.exp
import kotlin.math.floor

enum class ShoulderExtensionState { REFERENCE_EXTENSION, INCOMPLETE_EXTENSION, UNKNOWN }
data class ShoulderExtensionScore(val state: ShoulderExtensionState, val errorScore: Double?, val reason: String)
data class ShoulderExtensionParameters(val mean: Double, val scale: Double, val coefficient: Double,
    val intercept: Double, val lowerMargin: Double, val upperMargin: Double) {
    init {
        require(listOf(mean,scale,coefficient,intercept,lowerMargin,upperMargin).all { it.isFinite() })
        require(scale>0 && coefficient<0 && lowerMargin in 0.0..1.0 && upperMargin in 0.0..1.0 && lowerMargin<upperMargin)
    }
}
data class ShoulderExtensionModelInfo(val id: String, val assetSha256: String,
    val feature: String = "avg_elbow_p90_deg", val scoreMeaning: String = "uncalibrated_error_score",
    val scope: String = "incomplete overhead extension; one-participant development evaluation; live transfer pending")

class ShoulderExtensionModel private constructor(val info: ShoulderExtensionModelInfo,
    val parameters: ShoulderExtensionParameters) {
    companion object {
        const val ASSET = "shoulder_extension_model_v1.json"
        const val SHA256 = "c37f88616f9a84eb360fa50b889da567c209d6611d3f26890ee3820698184e09"
        fun parse(bytes: ByteArray): ShoulderExtensionModel {
            val hash=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            require(hash==SHA256) { "Unexpected shoulder model" }
            val root=JsonParser.parseString(bytes.toString(Charsets.UTF_8)).asJsonObject
            require(root["schema_version"].asString=="repai-shoulder-extension-model-v1")
            require(root["model_type"].asString=="standardized_binary_logistic_regression")
            require(root.getAsJsonArray("feature_names").map { it.asString }==listOf("avg_elbow_p90_deg"))
            require(root.getAsJsonArray("classes").map { it.asString }==listOf("correct_extension","incomplete_overhead_extension"))
            require(root["positive_class"].asString=="incomplete_overhead_extension")
            val feature=root.getAsJsonObject("feature_definition")
            require(feature["geometry"].asString=="pixel-aspect-correct image-plane joint angles")
            require(feature["percentile_method"].asString=="linear")
            require(feature["frame_quality_minimum_confidence"].asDouble==.6)
            fun single(key: String): Double = root.getAsJsonArray(key).also { require(it.size()==1) }[0].asDouble
            val band=root.getAsJsonObject("uncertainty_band")
            return ShoulderExtensionModel(ShoulderExtensionModelInfo(root["model_id"].asString,hash),
                ShoulderExtensionParameters(single("means"),single("scales"),single("coefficients"),
                    root["intercept"].asDouble,band["lower"].asDouble,band["upper"].asDouble))
        }
    }
}

object ShoulderExtensionMath {
    fun percentile90(values: List<Double>): Double {
        require(values.isNotEmpty() && values.all { it.isFinite() })
        val sorted=values.sorted();val index=.9*(sorted.size-1);val lower=floor(index).toInt()
        val upper=minOf(lower+1,sorted.lastIndex)
        return sorted[lower]+(sorted[upper]-sorted[lower])*(index-lower)
    }
    fun assess(feature: Double?, eligible: Boolean, p: ShoulderExtensionParameters): ShoulderExtensionScore {
        if(!eligible || feature==null || !feature.isFinite() || feature !in 0.0..180.0)
            return ShoulderExtensionScore(ShoulderExtensionState.UNKNOWN,null,"measurement_unavailable")
        val logit=p.intercept+p.coefficient*((feature-p.mean)/p.scale)
        val score=if(logit>=0) 1/(1+exp(-logit)) else exp(logit)/(1+exp(logit))
        return when {
            score>=p.upperMargin -> ShoulderExtensionScore(ShoulderExtensionState.INCOMPLETE_EXTENSION,score,"incomplete_overhead_extension")
            score<=p.lowerMargin -> ShoulderExtensionScore(ShoulderExtensionState.REFERENCE_EXTENSION,score,"reference_extension_observed")
            else -> ShoulderExtensionScore(ShoulderExtensionState.UNKNOWN,score,"model_margin_uncertain")
        }
    }
}

data class ShoulderExtensionInput(val feature: Double?, val eligible: Boolean,
    val reasons: List<String>, val samples: Int, val maximumGapMs: Long)

/** Raw bilateral angles and linear percentile, matching the frozen training definition. */
object ShoulderExtensionInputAdapter {
    fun extract(frames: List<ArmObservation>, event: ShoulderPressMotionEvent): ShoulderExtensionInput {
        fun bad(reason: String, size: Int=0, gap: Long=0)=ShoulderExtensionInput(null,false,listOf(reason),size,gap)
        if(event.status!=ShoulderPressMotionStatus.COMPLETED) return bad("cycle_not_completed")
        val window=frames.filter { it.timestampMs in event.startMs..event.endMs }
        if(window.isEmpty() || window.first().timestampMs!=event.startMs || window.last().timestampMs!=event.endMs)
            return bad("cycle_bounds_not_observed",window.size)
        if(window.zipWithNext().any { (a,b) -> b.timestampMs<=a.timestampMs }) return bad("invalid_observation_times",window.size)
        if(window.map { it.geometry.processedWidth to it.geometry.processedHeight }.distinct().size!=1)
            return bad("geometry_changed",window.size)
        val gap=window.zipWithNext().maxOfOrNull { (a,b) -> b.timestampMs-a.timestampMs } ?: 0
        if(window.size<6) return bad("fewer_than_six_model_measurements",window.size,gap)
        if(gap>350) return bad("model_measurement_gap",window.size,gap)
        val measured=window.map(ShoulderPressGeometry::measure)
        if(measured.any { it.issue!=null }) return bad("unreliable_cycle_measurements",window.size,gap)
        val values=measured.map { (checkNotNull(it.leftElbow)+checkNotNull(it.rightElbow))/2 }
        return ShoulderExtensionInput(ShoulderExtensionMath.percentile90(values),true,emptyList(),window.size,gap)
    }
}
