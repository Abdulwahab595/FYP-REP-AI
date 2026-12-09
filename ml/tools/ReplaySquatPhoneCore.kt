package com.repai.dataset.armcheck

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import java.io.File

/** Replay already-explored pose caches through the exact phone session/feature core.
 * This verifies implementation parity; it is not a fresh accuracy evaluation.
 */
fun main(args:Array<String>) {
    require(args.size==3) { "dataDirectory outputDirectory modelAsset" }
    val directory=File(args[0]);val output=File(args[1]);check(output.isDirectory || output.mkdirs())
    val model=SquatModelBundle.parse(File(args[2]).readBytes())
    fun JsonElement?.number():Double?=if(this==null || isJsonNull) null else asDouble
    var recordings=0;var observations=0;var reps=0
    for(poseFile in File(directory,"poses").listFiles().orEmpty().filter { it.extension=="json" }.sortedBy { it.name }) {
        val root=JsonParser.parseString(poseFile.readText()).asJsonObject
        val partition=root.getAsJsonObject("recording")["split"].asString
        val cycleFolder=if(partition=="test") "cycles_test" else "cycles"
        val frozen=JsonParser.parseString(File(directory,"$cycleFolder/${poseFile.name}").readText()).asJsonObject
        val side=SquatSide.entries.single { it.wireName==frozen["selected_leg"].asString }
        val session=SquatCoachSession("squat_${side.wireName}_0_${poseFile.nameWithoutExtension.replace('_','-')}",
            side,0,mapOf("mode" to "already_explored_cache_parity"),true,model,null)
        for(value in root.getAsJsonArray("frames")) {
            val frame=value.asJsonObject;val time=frame["time_ms"].asLong
            val points=frame.getAsJsonArray("landmarks").map { p -> val a=p.asJsonArray
                LandmarkSample(a[0].asInt,a[1].number(),a[2].number(),a[3].number(),a[4].number(),a[5].number()) }
            val width=frame["width"].asInt;val height=frame["height"].asInt
            session.append(SquatObservation(time,time*1_000_000,time,FrameGeometry(width,height,0,width,height),points))
        }
        val record=session.finish("offline_parity")
        File(output,poseFile.name).writeText(SquatCoachJson.encode(record.copy(frames=emptyList())))
        recordings++;observations+=record.frames.size;reps+=record.detectedReps
    }
    println("Replayed $recordings recordings, $observations observations and $reps completed cycles through phone core.")
}
