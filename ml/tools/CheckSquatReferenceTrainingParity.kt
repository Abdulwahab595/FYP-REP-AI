package com.repai.dataset.armcheck

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import java.io.File
import kotlin.math.abs

/** Original fitting windows only: verify Python/native bottom-feature parity, not accuracy. */
fun main(args:Array<String>) {
    require(args.size==3) { "projectDirectory receiptFile referenceAsset" }
    val project=File(args[0]);val data=File(project,"ml/data/squat")
    val audit=JsonParser.parseString(File(data,"v2-development/feature-audit-development.json").readText()).asJsonObject
    val frozen=JsonParser.parseString(File(data,"v1/model/frozen-model.json").readText()).asJsonObject
    val keys=frozen.getAsJsonArray("fitting_rep_keys").map { it.asString }.toSet()
    val model=SquatReferenceModel.parse(File(args[2]).readBytes())
    fun JsonElement?.number():Double?=if(this==null || isJsonNull) null else asDouble
    val framesByRecording=mutableMapOf<String,List<SquatObservation>>()
    var count=0;var maximumThighError=0.0;var maximumKneeError=0.0
    for(value in audit.getAsJsonArray("rows")) {
        val row=value.asJsonObject
        if(row["rep_key"].asString !in keys) continue
        check(row["split"].asString=="train")
        val id=row["recording_id"].asString
        val frames=framesByRecording.getOrPut(id) {
            JsonParser.parseString(File(data,"v1/poses/$id.json").readText()).asJsonObject.getAsJsonArray("frames").map { item ->
                val f=item.asJsonObject;val time=f["time_ms"].asLong;val width=f["width"].asInt;val height=f["height"].asInt
                val points=f.getAsJsonArray("landmarks").map { p -> val a=p.asJsonArray
                    LandmarkSample(a[0].asInt,a[1].number(),a[2].number(),a[3].number(),a[4].number(),a[5].number()) }
                SquatObservation(time,time*1_000_000,time,FrameGeometry(width,height,0,width,height),points)
            }
        }
        val w=row.getAsJsonObject("window")
        val event=CurlCycleObservation(CurlCycleObservationStatus.COMPLETED,null,w["start_ms"].asLong,
            w["bottom_ms"].asLong,w["end_ms"].asLong,w["confirmed_at_ms"].asLong,
            w["start_knee_degrees"].asDouble,w["minimum_knee_degrees"].asDouble,w["end_knee_degrees"].asDouble,
            w["descent_travel_degrees"].asDouble,w["ascent_travel_degrees"].asDouble,w["sample_count"].asInt,
            w["maximum_gap_ms"].asLong,CurlCycleEndpointEvidence.valueOf(w["start_evidence"].asString),
            CurlCycleEndpointEvidence.valueOf(w["end_evidence"].asString))
        val side=SquatSide.entries.single { it.wireName==row["selected_leg"].asString }
        val quality=SquatDepthInputAdapter.extract(frames,event,side)
        val actual=SquatBottomGeometry.extract(frames,event,side,quality)
        check(quality.eligible && actual.eligible)
        val thighError=abs(actual.thighMedian!!-row["hip_above_knee_bottom_median"].asDouble)
        val kneeError=abs(actual.kneeMedian!!-row["knee_bottom_median"].asDouble)
        check(thighError<1e-12 && kneeError<1e-9) { "Feature mismatch for ${row["rep_key"]}" }
        maximumThighError=maxOf(maximumThighError,thighError);maximumKneeError=maxOf(maximumKneeError,kneeError)
        check(model.absoluteScore(actual.thighMedian,true).uncalibratedScore!=null)
        count++
    }
    check(count==91 && framesByRecording.size==17)
    val result="""{"status":"passed","fitting_windows":$count,"fitting_recordings":${framesByRecording.size},"maximum_thigh_feature_error":$maximumThighError,"maximum_knee_feature_error":$maximumKneeError,"reference_asset_sha256":"${model.info.assetSha256}","claim":"implementation parity on original fitting windows, not new-person accuracy"}"""
    File(args[1]).also { it.parentFile.mkdirs();it.writeText(result+"\n") }
    println(result)
}
