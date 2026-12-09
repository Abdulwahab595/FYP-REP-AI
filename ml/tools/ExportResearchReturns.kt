package com.repai.dataset.armcheck

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import java.io.File
import java.security.MessageDigest

/** Offline window export using existing app resolver; no pose inference or APK change. */
fun main(args: Array<String>) {
    val input = File(args[0]); val output = File(args[1]); output.mkdirs()
    for (file in input.listFiles()!!.filter { it.name.endsWith(".replay.json") }.sortedBy { it.name }) {
        val clip = JsonParser.parseString(file.readText()).asJsonObject
        val frames = clip.getAsJsonArray("frames")
        val pending = CurlPendingReturn()
        val returns = frames.flatMap { element ->
            val frame = element.asJsonObject
            val issue = frame.getAsJsonObject("right")["landmark_quality_issue"]
            val angle = frame.getAsJsonObject("pixel_scaled_angles")["right_elbow"]
            pending.advance(frame["timestamp_ms"].asLong, if (angle.isJsonNull) null else angle.asDouble,
                if (issue.isJsonNull) null else issue.asString).finalized
        } + pending.finish(frames.last().asJsonObject["timestamp_ms"].asLong, CurlSetEnd.EXPLICIT_SET_END).finalized
        val rows = returns.map { r -> mapOf("cycle_id" to r.cycleId, "status" to r.status.name,
            "start_ms" to r.observedCycle.startMs, "end_ms" to r.returnTimestampMs,
            "finalized_at_ms" to r.finalizedAtMs, "reason" to r.reason) }
        File(output, file.name.replace(".replay.json", ".windows.json")).writeText(
            GsonBuilder().setPrettyPrinting().serializeNulls().create().toJson(mapOf("source_replay" to file.name,
                "source_replay_sha256" to MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) },
                "side" to "right", "role" to "development_only_not_truth", "windows" to rows)))
    }
}
