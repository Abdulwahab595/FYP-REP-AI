package com.repai.dataset.armcheck

import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import java.io.File
import java.security.MessageDigest

/** Replays selected knee angles through the shared causal motion algorithm.
 * The observer's legacy elbow field names are translated to knee names here.
 * No existing curl configuration, caller or saved result is changed.
 */
internal fun squatObserverSettings(configFile: File): CurlCycleObserverConfig {
    val config = JsonParser.parseString(configFile.readText()).asJsonObject
    return CurlCycleObserverConfig(
        minimumFlexionTravelDegrees = config["minimumFlexionTravelDegrees"].asDouble,
        minimumExtensionTravelDegrees = config["minimumExtensionTravelDegrees"].asDouble,
        reversalHysteresisDegrees = config["reversalHysteresisDegrees"].asDouble,
        directionConfirmationMs = config["directionConfirmationMs"].asLong,
        endpointStableMs = config["endpointStableMs"].asLong,
        endpointToleranceDegrees = config["endpointToleranceDegrees"].asDouble,
        minimumCycleDurationMs = config["minimumCycleDurationMs"].asLong,
        maximumCycleDurationMs = config["maximumCycleDurationMs"].asLong,
        maximumFrameGapMs = config["maximumFrameGapMs"].asLong,
        smoothingTimeConstantMs = config["smoothingTimeConstantMs"].asDouble,
        maximumAngularSpeedDegreesPerSecond = config["maximumAngularSpeedDegreesPerSecond"].asDouble)
}

fun main(args: Array<String>) {
    val input = File(args[0]); val output = File(args[1]); output.mkdirs()
    val configFile = File(args[2])
    val settings = squatObserverSettings(configFile)
    val gson = GsonBuilder().setPrettyPrinting().serializeNulls().create()
    fun hash(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
        .joinToString("") { "%02x".format(it) }
    for (file in input.listFiles()!!.filter { it.extension == "json" }.sortedBy { it.name }) {
        val clip = JsonParser.parseString(file.readText()).asJsonObject
        val observer = CurlCycleObserver(settings)
        val events = mutableListOf<CurlCycleObservation>()
        for (element in clip.getAsJsonArray("frames")) {
            val frame = element.asJsonObject
            val angle = frame["knee_degrees"]
            val issue = frame["issue"]
            observer.advance(frame["time_ms"].asLong,
                if (angle.isJsonNull) null else angle.asDouble,
                if (issue.isJsonNull) null else issue.asString)?.let(events::add)
        }
        observer.finish()?.let(events::add)
        val rows = events.map { e -> mapOf(
            "status" to e.status.name, "reason" to e.reason,
            "start_ms" to e.startMs, "bottom_ms" to e.flexionPeakMs,
            "end_ms" to e.endMs, "confirmed_at_ms" to e.confirmedAtMs,
            "start_knee_degrees" to e.startExtensionDegrees,
            "minimum_knee_degrees" to e.minimumElbowDegrees,
            "end_knee_degrees" to e.endExtensionDegrees,
            "descent_travel_degrees" to e.flexionTravelDegrees,
            "ascent_travel_degrees" to e.extensionTravelDegrees,
            "sample_count" to e.sampleCount, "maximum_gap_ms" to e.maximumSampleGapMs,
            "start_evidence" to e.startEvidence.name, "end_evidence" to e.endEvidence.name) }
        File(output, file.name).writeText(gson.toJson(mapOf(
            "schema_version" to "squat-observed-cycles-v1", "signal_sha256" to hash(file),
            "observer_config_sha256" to hash(configFile), "selected_leg" to clip["selected_leg"].asString,
            "recording" to clip["recording"], "events" to rows)))
    }
}
