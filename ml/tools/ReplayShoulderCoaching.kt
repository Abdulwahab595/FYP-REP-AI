package com.repai.dataset.pressreplay

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import com.repai.dataset.armcheck.*
import com.repai.dataset.rep.ShoulderPressMotionEvent
import com.repai.dataset.rep.ShoulderPressMotionStatus
import java.io.File
import kotlin.math.roundToLong

private fun observation(f:com.google.gson.JsonObject):ArmObservation {
    val time=f["time_ms"].asLong;val w=f["width"].asInt;val h=f["height"].asInt
    val points=f.getAsJsonArray("landmarks").mapIndexed { i,p -> val a=p.asJsonArray
        LandmarkSample(i,a[0].asDouble,a[1].asDouble,a[2].asDouble,a[3].asDouble,a[4].asDouble) }
    return ArmObservation(time,time*1_000_000,time,FrameGeometry(w,h,0,w,h),points,
        ArmGeometry.angles(points),ArmGeometry.angles(points,w.toDouble(),h.toDouble()))
}

private fun interpolate(frames:List<ArmObservation>,fps:Int?):List<ArmObservation> {
    if(fps==null) return frames
    val result=mutableListOf<ArmObservation>();var cursor=0;var n=0L
    while(true) {
        val time=(frames.first().timestampMs+n*1000.0/fps).roundToLong()
        if(time>frames.last().timestampMs) break
        while(cursor+1<frames.lastIndex && frames[cursor+1].timestampMs<time) cursor++
        val a=frames[cursor];val b=frames[minOf(cursor+1,frames.lastIndex)]
        val fraction=if(a.timestampMs==b.timestampMs) 0.0 else (time-a.timestampMs).toDouble()/(b.timestampMs-a.timestampMs)
        val points=a.landmarks.zip(b.landmarks).map { (p,q) ->
            fun mix(x:Double?,y:Double?):Double?=if(x==null || y==null) null else x+(y-x)*fraction
            LandmarkSample(p.index,mix(p.x,q.x),mix(p.y,q.y),mix(p.z,q.z),mix(p.visibility,q.visibility),mix(p.presence,q.presence)) }
        result+=a.copy(timestampMs=time,sourceImageTimestampNs=time*1_000_000,receivedElapsedRealtimeMs=time,
            landmarks=points,normalizedAngles=ArmGeometry.angles(points),
            pixelScaledAngles=ArmGeometry.angles(points,a.geometry.processedWidth.toDouble(),a.geometry.processedHeight.toDouble()))
        n++
    }
    return result
}

fun main(args:Array<String>) {
    require(args.size==3) { "auditDirectory outputDirectory candidateSummary" }
    val audit=File(args[0]);val output=File(args[1]);check(output.isDirectory||output.mkdirs())
    val references=JsonParser.parseString(File(args[2]).readText()).asJsonObject.getAsJsonArray("recordings")
        .associate { e -> val r=e.asJsonObject;r["id"].asString to r["audited_peak_candidates"].asInt }
    val gson=GsonBuilder().setPrettyPrinting().serializeNulls().create()
    val summaries=mutableListOf<Map<String,Any?>>()
    for(file in File(audit,"poses").listFiles().orEmpty().filter { it.extension=="json" }.sortedBy { it.name }) {
        val source=JsonParser.parseString(file.readText()).asJsonObject;val record=source.getAsJsonObject("recording")
        val frames=source.getAsJsonArray("frames").map { observation(it.asJsonObject) }
        val id=record["id"].asString
        for(fps in listOf<Int?>(null,15,30)) {
            val mode=fps?.let { "interpolated_${it}fps" }?:"source_samples"
            val counter=ShoulderPressCounter();val events=mutableListOf<ShoulderPressMotionEvent>()
            val trace=mutableListOf<Map<String,Any?>>()
            for(frame in interpolate(frames,fps)) {
                counter.advance(frame)?.let { events+=it }
                val measured=ShoulderPressGeometry.measure(frame)
                trace+=mapOf("time_ms" to frame.timestampMs,"mean_elbow" to if(measured.leftElbow!=null && measured.rightElbow!=null) (measured.leftElbow+measured.rightElbow)/2 else null,
                    "press_position" to measured.pressPosition,"active" to counter.active,"armed" to counter.armed,
                    "count" to counter.count,"issue" to counter.issue)
            }
            val streamed=counter.count
            counter.finish()?.let { events+=it }
            check(counter.count==streamed) { "Finish fabricated a repetition." }
            val summary=mapOf("id" to id,"relative_path" to record["relative_path"].asString,
                "mode" to mode,"count" to counter.count,"reference_candidates" to references.getValue(id),
                "matches_reference" to (counter.count==references.getValue(id)),
                "completion_times_ms" to events.filter { it.status==ShoulderPressMotionStatus.COMPLETED }.map { it.confirmedAtMs },
                "unfinished_events" to events.filter { it.status!=ShoulderPressMotionStatus.COMPLETED }.map { it.reason })
            summaries+=summary
            File(output,"${id}__${mode}.json").writeText(gson.toJson(mapOf("summary" to summary,"events" to events,"frames" to trace)))
        }
    }
    File(output,"summary.json").writeText(gson.toJson(mapOf("scope" to "Development JVM replay against assisted candidate annotations; interpolation cases are cadence sensitivity probes, not new measurements or live accuracy.","results" to summaries)))
    println("Completed ${summaries.size} coaching replay cases; ${summaries.count { it["matches_reference"]==true }} match candidate counts.")
}
