package com.repai.dataset.pressintegration

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import com.repai.dataset.armcheck.*
import java.io.File
import kotlin.math.abs

fun main(args: Array<String>) {
    require(args.size==4) { "poseDirectory modelFile expectedCompatibility outputDirectory" }
    val model=ShoulderExtensionModel.parse(File(args[1]).readBytes())
    val expected=JsonParser.parseString(File(args[2]).readText()).asJsonArray.map { it.asJsonObject }
    val output=File(args[3]);check(output.isDirectory || output.mkdirs())
    val gson=GsonBuilder().setPrettyPrinting().serializeNulls().create()
    var comparisons=0;var maxFeatureDelta=0.0;var maxScoreDelta=0.0
    var corrections=0;var unknown=0;var counts=0;var files=0
    for(file in File(args[0]).listFiles().orEmpty().filter { it.extension=="json" }.sortedBy { it.name }) {
        val source=JsonParser.parseString(file.readText()).asJsonObject
        val id=source.getAsJsonObject("recording")["id"].asString
        val session=ShoulderCoachSession("press_1_${id.replace('_','-')}",1,emptyMap(),true,model,null,100)
        for(value in source.getAsJsonArray("frames")) {
            val f=value.asJsonObject;val t=f["time_ms"].asLong;val w=f["width"].asInt;val h=f["height"].asInt
            val points=f.getAsJsonArray("landmarks").mapIndexed { index,p -> val a=p.asJsonArray
                LandmarkSample(index,a[0].asDouble,a[1].asDouble,a[2].asDouble,a[3].asDouble,a[4].asDouble) }
            session.append(ArmObservation(t,t*1_000_000,t,FrameGeometry(w,h,0,w,h),points,
                ArmGeometry.angles(points),ArmGeometry.angles(points,w.toDouble(),h.toDouble())))
        }
        val record=session.finish("source_replay")
        check(record.reps.size==expected.count { it["id"].asString==id })
        for(rep in record.reps) {
            val e=expected.single { it["id"].asString==id && it["rep"].asInt==rep.number }
            check(rep.motion.startMs==e["start_ms"].asLong && rep.motion.endMs==e["end_ms"].asLong)
            val featureDelta=abs(checkNotNull(rep.input.feature)-e["feature"].asDouble)
            val scoreDelta=abs(checkNotNull(rep.result.errorScore)-e["score"].asDouble)
            check(featureDelta<1e-9 && scoreDelta<1e-12)
            maxFeatureDelta=maxOf(maxFeatureDelta,featureDelta);maxScoreDelta=maxOf(maxScoreDelta,scoreDelta)
            val state=when(e["decision"].asString) {
                "UNKNOWN" -> ShoulderExtensionState.UNKNOWN
                "correct_extension" -> ShoulderExtensionState.REFERENCE_EXTENSION
                "incomplete_overhead_extension" -> ShoulderExtensionState.INCOMPLETE_EXTENSION
                else -> error("Unexpected reference result")
            }
            check(rep.result.state==state)
            if(state==ShoulderExtensionState.INCOMPLETE_EXTENSION) corrections++
            if(state==ShoulderExtensionState.UNKNOWN) unknown++
            comparisons++
        }
        check(ShoulderCoachJson.decode(ShoulderCoachJson.encode(record))==record)
        File(output,"$id.json").writeText(ShoulderCoachJson.encode(record))
        counts+=record.detectedReps;files++
    }
    val summary=mapOf("source_clips" to files,"counted_movements" to counts,"model_comparisons" to comparisons,
        "maximum_feature_delta_deg" to maxFeatureDelta,"maximum_error_score_delta" to maxScoreDelta,
        "incomplete_extension_results" to corrections,"unknown_results" to unknown,
        "scope" to "Actual Kotlin session/model arithmetic parity on previously explored source replays; not live accuracy or new independent model evaluation")
    File(output,"summary.json").writeText(gson.toJson(summary));println(gson.toJson(summary))
}
