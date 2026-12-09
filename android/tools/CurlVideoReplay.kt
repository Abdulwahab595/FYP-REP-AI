package com.repai.dataset.tools

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.repai.dataset.armcheck.*
import java.io.File
import java.security.MessageDigest

/**
 * Development-only replay of extracted observations through the actual Kotlin
 * geometry, unchanged counter, independent cycle observer and measurements.
 *
 * Usage: CurlVideoReplayKt input.landmarks.json output.replay.json
 * Raw landmarks remain in the input; output references its SHA-256. Both physical
 * sides are replayed separately. No active arm, actual rep count or form label is
 * inferred from a filename, counter result, visibility or observer completion.
 */
fun main(args: Array<String>) {
    require(args.size == 2) { "Usage: CurlVideoReplayKt input.landmarks.json output.replay.json" }
    val input = File(args[0]).canonicalFile
    val output = File(args[1]).canonicalFile
    require(input.isFile) { "Missing input: $input" }
    require(input != output) { "Replay output must not overwrite raw observations." }
    val source = input.reader(Charsets.UTF_8).use { JsonParser.parseReader(it).asJsonObject }
    require(source.get("schema_version")?.asString == "development-video-landmarks-v1") { "Unsupported observation schema." }
    val inputFrames = source.getAsJsonArray("frames") ?: error("Missing frames array.")
    val observations = inputFrames.map { element -> observation(element.asJsonObject) }
    val sourceFrameIndices = inputFrames.map { it.asJsonObject.requiredLong("source_frame_index") }
    val configuration = CurlCycleObserverConfig()
    val sideReplays = ActiveArm.values().associateWith { side -> replay(side, observations, configuration) }

    val frames = observations.mapIndexed { index, frame ->
        linkedMapOf<String, Any?>(
            "source_frame_index" to sourceFrameIndices[index],
            "timestamp_ms" to frame.timestampMs,
            "normalized_angles" to frame.normalizedAngles,
            "pixel_scaled_angles" to frame.pixelScaledAngles,
            "left" to sideReplays.getValue(ActiveArm.LEFT).frameResults[index],
            "right" to sideReplays.getValue(ActiveArm.RIGHT).frameResults[index]
        )
    }
    val metadataKeys = listOf("source_file", "source_sha256", "model_file", "model_sha256", "mediapipe_version",
        "running_mode", "target_sample_interval_ms", "timestamp_source", "geometry_note", "timing_note",
        "intended_label_source", "physical_arm_confirmation", "actual_rep_count_confirmation")
    val result = linkedMapOf<String, Any?>(
        "schema_version" to "development-video-kotlin-replay-v1",
        "evaluation_role" to "development_only_not_independent_accuracy_test",
        "input_landmarks_file" to input.path,
        "input_landmarks_sha256" to sha256(input),
        "source_metadata" to metadataKeys.associateWith { source.get(it) },
        "frame_count" to frames.size,
        "form_assessment_produced" to false,
        "ground_truth_used" to false,
        "side_selection" to "both_physical_sides_independently_no_inferred_active_arm",
        "angle_units" to "degrees_2d_projected",
        "observer_configuration" to configuration,
        "observer_note" to "Provisional signal cycles, separate from the unchanged demo counter; completion is not a form verdict or a verified physical rep.",
        "measurement_note" to "Raw extrema and interpolated P10/P90 describe only the selected interval's usable samples. Torso coordinates are 2D shoulder-relative positions normalized by selected shoulder-to-hip pixel length; no form thresholds are applied.",
        "measurement_window_note" to "Completed cycle windows include start_ms through end_ms. Interrupted/incomplete windows extend through confirmed_at_ms to retain interruption evidence. Confirmation samples after a completed endpoint are excluded.",
        "sides" to sideReplays.mapKeys { it.key.wireName }.mapValues { it.value.summary },
        "frames" to frames
    )
    output.parentFile?.mkdirs()
    val gson = GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
        .serializeNulls().setPrettyPrinting().create()
    output.writeText(gson.toJson(result) + "\n", Charsets.UTF_8)
    println("Saved ${output.path}: ${frames.size} observations; " + ActiveArm.values().joinToString(", ") { side ->
        val summary = sideReplays.getValue(side).summary
        "${side.wireName} counter=${summary["counter_completed_count"]}, observer=${summary["observer_completed_count"]}"
    })
}

private data class ReplayFrameResult(
    val landmarkQualityIssue: String?,
    val counter: CounterStep,
    val observerInputIssue: String?
)

private data class SideReplay(val frameResults: List<ReplayFrameResult>, val summary: Map<String, Any?>)

private fun replay(side: ActiveArm, observations: List<ArmObservation>, config: CurlCycleObserverConfig): SideReplay {
    val counter = SelectedArmCounter(side)
    val observer = CurlCycleObserver(config)
    val events = mutableListOf<CurlCycleObservation>()
    val frames = observations.map { frame ->
        val issue = ArmGeometry.qualityIssue(frame.landmarks, side)
        val counting = counter.advance(frame.timestampMs, frame.pixelScaledAngles, issue)
        observer.advance(frame.timestampMs, side.elbow(frame.pixelScaledAngles), issue)?.let { events.add(it) }
        ReplayFrameResult(issue, counting, observer.lastInputIssue)
    }
    observer.finish()?.let { events.add(it) }
    val cycleResults = events.mapIndexed { index, event ->
        val completed = event.status == CurlCycleObservationStatus.COMPLETED
        val windowEnd = if (completed) event.endMs else event.confirmedAtMs
        val indices = observations.indices.filter { observations[it].timestampMs in event.startMs..windowEnd }
        val measurements = CurlRepMeasurements(side, config.maximumFrameGapMs, maximumSamples = maxOf(1, indices.size))
        measurements.start()
        indices.forEach { measurements.append(observations[it], frames[it].observerInputIssue) }
        val summary = measurements.finish(completed)
        linkedMapOf<String, Any?>(
            "observation_index" to index + 1,
            "cycle_observation" to event,
            "measurement_window_start_ms" to event.startMs,
            "measurement_window_end_ms" to windowEnd,
            "first_input_sample_index" to indices.firstOrNull(),
            "last_input_sample_index" to indices.lastOrNull(),
            "measurements" to compactMeasurements(summary)
        )
    }
    fun issueCounts(select: (ReplayFrameResult) -> String?) = frames.groupingBy { select(it) ?: "none" }.eachCount().toSortedMap()
    val summary = linkedMapOf<String, Any?>(
        "physical_side" to side.wireName,
        "counter_completed_count" to counter.total,
        "counter_unfinished_at_end" to counter.isActive(),
        "observer_completed_count" to events.count { it.status == CurlCycleObservationStatus.COMPLETED },
        "observer_interrupted_count" to events.count { it.status == CurlCycleObservationStatus.INTERRUPTED },
        "observer_incomplete_count" to events.count { it.status == CurlCycleObservationStatus.INCOMPLETE },
        "landmark_quality_issue_counts" to issueCounts { it.landmarkQualityIssue },
        "counter_input_issue_counts" to issueCounts { it.counter.qualityIssue },
        "observer_input_issue_counts" to issueCounts { it.observerInputIssue },
        "cycles" to cycleResults
    )
    return SideReplay(frames, summary)
}

private fun compactMeasurements(value: CurlCycleMeasurements): Map<String, Any?> = linkedMapOf(
    "physical_side" to value.side.wireName,
    "completed_boundary" to value.completedBoundary,
    "sample_count" to value.samples.size,
    "duration_ms" to value.durationMs,
    "elbow_degrees" to compactRange(value.elbowDegrees),
    "shoulder_degrees" to compactRange(value.shoulderDegrees),
    "elbow_along_torso" to compactRange(value.elbowAlongTorso),
    "elbow_perpendicular_to_torso" to compactRange(value.elbowPerpendicularToTorso),
    "lost_tracking_samples" to value.lostTrackingSamples,
    "longest_lost_tracking_run" to value.longestLostTrackingRun,
    "tracking_quality_fraction" to value.trackingQualityFraction,
    "usable_measurement_fraction" to value.usableMeasurementFraction,
    "gap_count" to value.gapCount,
    "largest_gap_ms" to value.largestGapMs,
    "has_complete_observations" to value.hasCompleteObservations,
    "insufficiencies" to value.insufficiencies.map { it.name }
)

private fun compactRange(value: MeasurementRange?): Map<String, Any>? = value?.let {
    linkedMapOf("sample_count" to it.sampleCount, "minimum" to it.minimum, "maximum" to it.maximum,
        "range" to it.range, "p10" to it.p10, "p90" to it.p90, "robust_range" to it.robustRange)
}

private fun observation(frame: JsonObject): ArmObservation {
    val geometryJson = frame.getAsJsonObject("geometry") ?: error("Missing geometry.")
    val geometry = FrameGeometry(
        geometryJson.requiredInt("source_width"), geometryJson.requiredInt("source_height"),
        geometryJson.requiredInt("source_rotation_degrees"), geometryJson.requiredInt("processed_width"),
        geometryJson.requiredInt("processed_height")
    )
    val landmarks = (frame.getAsJsonArray("landmarks") ?: error("Missing landmarks array.")).map { element ->
        val point = element.asJsonObject
        LandmarkSample(point.requiredInt("index"), point.optionalDouble("x"), point.optionalDouble("y"),
            point.optionalDouble("z"), point.optionalDouble("visibility"), point.optionalDouble("presence"))
    }
    return ArmObservation(
        frame.requiredLong("timestamp_ms"), frame.requiredLong("source_image_timestamp_ns"),
        frame.requiredLong("received_elapsed_realtime_ms"), geometry, landmarks,
        ArmGeometry.angles(landmarks),
        ArmGeometry.angles(landmarks, geometry.processedWidth.toDouble(), geometry.processedHeight.toDouble())
    )
}

private fun JsonObject.requiredLong(key: String): Long {
    val value = get(key) ?: error("Missing $key.")
    require(value.isJsonPrimitive && value.asJsonPrimitive.isNumber) { "$key must be numeric." }
    return value.asBigDecimal.longValueExact()
}

private fun JsonObject.requiredInt(key: String): Int {
    val value = requiredLong(key)
    require(value in Int.MIN_VALUE..Int.MAX_VALUE) { "$key is outside the integer range." }
    return value.toInt()
}

private fun JsonObject.optionalDouble(key: String): Double? {
    val value = get(key) ?: return null
    if (value.isJsonNull) return null
    require(value.isJsonPrimitive && value.asJsonPrimitive.isNumber) { "$key must be numeric or null." }
    return value.asDouble.takeIf { it.isFinite() }
}

private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { stream ->
        val buffer = ByteArray(1024 * 1024)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
