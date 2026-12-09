package com.repai.dataset.pressreplay

import android.graphics.PointF
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.repai.dataset.features.FeatureExtractor
import com.repai.dataset.rep.ShoulderPressRepDetector
import java.io.File
import kotlin.math.roundToLong

private data class Sample(val time:Long,val width:Int,val height:Int,val points:List<List<Double>>)

private fun parseSamples(frames:JsonArray):List<Sample> = frames.map { element ->
    val f=element.asJsonObject
    Sample(f["time_ms"].asLong,f["width"].asInt,f["height"].asInt,
        f.getAsJsonArray("landmarks").map { a -> a.asJsonArray.map { it.asDouble } })
}

private fun cadence(input:List<Sample>,fps:Int?):List<Sample> {
    if(fps==null) return input
    val result=mutableListOf<Sample>();var cursor=0;var n=0L
    while(true) {
        val time=(input.first().time+n*1000.0/fps).roundToLong()
        if(time>input.last().time) break
        while(cursor+1<input.lastIndex && input[cursor+1].time<time) cursor++
        val a=input[cursor];val b=input[minOf(cursor+1,input.lastIndex)]
        val fraction=if(a.time==b.time) 0.0 else (time-a.time).toDouble()/(b.time-a.time)
        val points=if(a.points.size==33 && b.points.size==33) a.points.indices.map { i ->
            a.points[i].indices.map { j -> a.points[i][j]+fraction*(b.points[i][j]-a.points[i][j]) }
        } else emptyList()
        result+=Sample(time,a.width,a.height,points);n++
    }
    return result
}

private fun replay(samples:List<Sample>,pixels:Boolean):JsonObject {
    FeatureExtractor.reset()
    val detector=ShoulderPressRepDetector();detector.reset()
    val counted=mutableListOf<Long>();val trace=JsonArray()
    for(sample in samples) {
        if(sample.points.size!=33) continue
        fun p(i:Int):PointF {
            val v=sample.points[i]
            return PointF((v[0]*(if(pixels)sample.width else 1)).toFloat(),
                (v[1]*(if(pixels)sample.height else 1)).toFloat())
        }
        val frame=FeatureExtractor.extractFeatures(p(11),p(23),p(25),p(27),p(13),p(15),p(12),p(14),p(16),p(24))
        val average=(frame.elbowAngle+frame.rightElbowAngle)/2.0
        val phase=if(average>150) "up" else if(average<95) "down" else "mid"
        val complete=detector.processFrame(phase,-1.0,frame.elbowAngle,frame.rightElbowAngle)
        // Match the original PoseEstimator's additional post-process sync call.
        detector.syncMovementStart(FeatureExtractor.isShoulderPressMovementStarted())
        if(complete) counted+=sample.time
        trace.add(JsonObject().apply {
            addProperty("time_ms",sample.time);addProperty("smoothed_avg_elbow_deg",average)
            addProperty("movement_started",FeatureExtractor.isShoulderPressMovementStarted())
            addProperty("active",detector.isRepActive());addProperty("completed",complete)
        })
    }
    val preserve=detector.shouldPreserveActiveRepOnShutdown()
    val finalCount=detector.finalizeSession()
    return JsonObject().apply {
        addProperty("streamed_count",counted.size);addProperty("count_after_finish",finalCount)
        addProperty("finish_added_count",finalCount-counted.size)
        addProperty("pending_peak_preserved_before_finish",preserve)
        add("completion_times_ms",JsonArray().apply { counted.forEach { add(it) } })
        add("frames",trace)
    }
}

fun main(args:Array<String>) {
    require(args.size==3) { "auditDirectory outputDirectory candidateSummary" }
    val audit=File(args[0]);val output=File(args[1]);check(output.isDirectory||output.mkdirs())
    val references=JsonParser.parseString(File(args[2]).readText()).asJsonObject.getAsJsonArray("recordings")
        .associate { e -> val r=e.asJsonObject;r["id"].asString to r["audited_peak_candidates"].asInt }
    val gson=GsonBuilder().setPrettyPrinting().serializeNulls().create()
    val results=JsonArray()
    for(file in File(audit,"poses").listFiles().orEmpty().filter { it.extension=="json" }.sortedBy { it.name }) {
        val source=JsonParser.parseString(file.readText()).asJsonObject
        val record=source.getAsJsonObject("recording");val id=record["id"].asString
        val observations=parseSamples(source.getAsJsonArray("frames"))
        for(fps in listOf<Int?>(null,15,30)) for(pixels in listOf(false,true)) {
            val mode=(if(pixels)"aspect_corrected" else "legacy_normalized")+"_"+(fps?.let { "interpolated_${it}fps" }?:"source_samples")
            val result=replay(cadence(observations,fps),pixels)
            val summary=result.deepCopy().apply {
                remove("frames");addProperty("id",id);addProperty("relative_path",record["relative_path"].asString)
                addProperty("mode",mode);addProperty("reference_candidates",references.getValue(id))
                addProperty("matches_reference_after_finish",get("count_after_finish").asInt==references.getValue(id))
            }
            result.addProperty("id",id);result.addProperty("mode",mode)
            File(output,"${id}__${mode}.json").writeText(gson.toJson(result))
            results.add(summary)
        }
        println("Replayed unchanged legacy counter: $id")
    }
    File(output,"summary.json").writeText(gson.toJson(JsonObject().apply {
        addProperty("scope","Exact legacy FeatureExtractor and ShoulderPressRepDetector JVM replay; sampled source observations; interpolated cadences are software sensitivity probes, not new pose measurements or live accuracy.")
        add("results",results)
    }))
    println("Completed ${results.size()} legacy replay cases.")
}
