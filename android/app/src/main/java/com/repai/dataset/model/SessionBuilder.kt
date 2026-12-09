package com.repai.dataset.model

import android.util.Log

/**
 * Groups individual FrameData into repetitions.
 */
class SessionBuilder {

    private val currentRepFrames = mutableListOf<FrameData>()
    private val reps = mutableListOf<List<FrameData>>()
    private var currentLabel: String = "correct"
    private var currentExercise: ExerciseType = ExerciseType.SQUAT
    private var userId: String = "user_01"
    private var fps: Int = 30
    private var discardedShortReps = 0
    private var discardedLongReps = 0

    companion object {
        private const val MIN_VALID_FRAMES = 20
        private const val MAX_FRAMES = 120
    }

    /**
     * Sets the label for the current session.
     */
    fun setLabel(label: String) {
        currentLabel = label
    }

    /**
     * Sets the exercise name for the current session.
     */
    fun setExercise(exercise: ExerciseType) {
        currentExercise = exercise
    }

    /**
     * Sets the user ID for the current session.
     */
    fun setUserId(id: String) {
        userId = id
    }

    /**
     * Sets the FPS for the current session.
     */
    fun setFps(fpsValue: Int) {
        fps = fpsValue
    }

    /**
     * Adds a frame to the current repetition buffer.
     * If a rep is detected, the buffer is saved as a complete rep and cleared.
     */
    fun addFrame(frame: FrameData, repDetected: Boolean) {
        currentRepFrames.add(frame)

        if (repDetected) {
            val processedFrames = currentRepFrames.toList()
            val frameCount = processedFrames.size
            
            // Validate and save
            if (frameCount in MIN_VALID_FRAMES..MAX_FRAMES) {
                reps.add(processedFrames)
                Log.d("SessionBuilder", "Rep preserved full: $frameCount frames")
            } else {
                if (frameCount < MIN_VALID_FRAMES) discardedShortReps++
                if (frameCount > MAX_FRAMES) discardedLongReps++
                Log.d("SessionBuilder", "Rep discarded (invalid size): $frameCount frames")
            }

            currentRepFrames.clear()
        }
    }

    /**
     * Forces finalization of the current frame buffer.
     * Used at shutdown to capture the last incomplete repetition if valid and active.
     */
    fun finalizeActiveRep(isGenuinelyActive: Boolean) {
        if (currentRepFrames.isEmpty() || !isGenuinelyActive) {
            currentRepFrames.clear()
            return
        }

        Log.d("SessionBuilder", "Finalizing active rep during shutdown")
        val processedFrames = currentRepFrames.toList()
        val frameCount = processedFrames.size

        // Validate and save using the same logic as addFrame
        if (frameCount in MIN_VALID_FRAMES..MAX_FRAMES) {
            reps.add(processedFrames)
            Log.d("SessionBuilder", "Rep preserved full: $frameCount frames")
        } else {
            if (frameCount < MIN_VALID_FRAMES) discardedShortReps++
            if (frameCount > MAX_FRAMES) discardedLongReps++
            Log.d("SessionBuilder", "Rep discarded (invalid size): $frameCount frames")
        }

        currentRepFrames.clear()
    }

    /**
     * Returns the list of completed repetitions.
     */
    fun getReps(): List<List<FrameData>> {
        return reps
    }

    /**
     * Returns the count of completed repetitions.
     */
    fun getRepCount(): Int = reps.size

    fun getDiscardedShortRepCount(): Int = discardedShortReps
    fun getDiscardedLongRepCount(): Int = discardedLongReps

    fun getCurrentLabel(): String = currentLabel

    fun getCurrentExercise(): ExerciseType = currentExercise

    fun hasActiveRep(): Boolean = currentRepFrames.isNotEmpty()

    fun isDataCaptured(): Boolean = hasActiveRep() || getRepCount() > 0

    /**
     * Resets the session builder state for a new recording.
     */
    fun reset() {
        currentRepFrames.clear()
        reps.clear()
        discardedShortReps = 0
        discardedLongReps = 0
        Log.d("SessionBuilder", "Session state reset")
    }

    fun toJsonString(): String {
        val json = StringBuilder()

        json.append("{")
        json.append("\"session_id\":\"session_${System.currentTimeMillis()}\",")
        json.append("\"user_id\":\"$userId\",")
        json.append("\"exercise\":\"${currentExercise.name.lowercase()}\",")
        json.append("\"label\":\"$currentLabel\",")
        json.append("\"fps\":$fps,")
        json.append("\"reps\":[")

        for (i in reps.indices) {
            val rep = reps[i]

            json.append("{")
            json.append("\"rep_id\":${i + 1},")
            json.append("\"frame_count\":${rep.size},")
            json.append("\"frames\":[")

            var prevAngularVelocity = 0.0
            for (j in rep.indices) {
                val frame = rep[j]

                json.append("{")
                json.append("\"frame_id\":${frame.frameId},")
                json.append("\"timestamp\":${frame.timestamp},")
                json.append("\"features\":{")
                json.append("\"knee_angle\":${"%.2f".format(frame.kneeAngle)},")
                json.append("\"hip_angle\":${"%.2f".format(frame.hipAngle)},")
                json.append("\"elbow_angle\":${"%.2f".format(frame.elbowAngle)},")
                json.append("\"right_elbow_angle\":${"%.2f".format(frame.rightElbowAngle)},")
                json.append("\"back_angle\":${"%.2f".format(frame.backAngle)},")
                json.append("\"left_shoulder_angle\":${"%.2f".format(frame.leftShoulderAngle)},")
                json.append("\"right_shoulder_angle\":${"%.2f".format(frame.rightShoulderAngle)},")
                json.append("\"velocity\":${"%.2f".format(frame.velocity)},")
                json.append("\"phase\":\"${frame.phase}\",")
                val avgElbow = (frame.elbowAngle + frame.rightElbowAngle) / 2.0
                val lrAsymmetry = kotlin.math.abs(frame.elbowAngle - frame.rightElbowAngle)
                val angularVelocity = if (j == 0) 0.0 else {
                    val dtMs = frame.timestamp - rep[j - 1].timestamp
                    if (dtMs == 0L) 0.0 else (frame.elbowAngle - rep[j - 1].elbowAngle) / dtMs * 1000.0
                }
                val angularAcceleration = if (j < 2) 0.0 else {
                    val dtMs = frame.timestamp - rep[j - 1].timestamp
                    if (dtMs == 0L) 0.0 else (angularVelocity - prevAngularVelocity) / dtMs * 1000.0
                }
                prevAngularVelocity = angularVelocity
                json.append("\"avg_elbow_angle\":${"%.2f".format(avgElbow)},")
                json.append("\"left_right_asymmetry\":${"%.2f".format(lrAsymmetry)},")
                json.append("\"angular_velocity\":${"%.2f".format(angularVelocity)},")
                json.append("\"angular_acceleration\":${"%.2f".format(angularAcceleration)}")
                json.append("}")
                json.append("}")

                if (j != rep.size - 1) json.append(",")
            }

            json.append("],")

            // Rep-level semantic summary (derived from stored frames, serialization-only)
            if (rep.isEmpty()) {
                json.append("\"rep_summary\":{}")
            } else {
                val firstBackAngle = rep[0].backAngle
                var maxElbow = Double.NEGATIVE_INFINITY
                var minElbow = Double.POSITIVE_INFINITY
                var maxAsymmetry = 0.0
                var backAngleSum = 0.0
                var maxBackDeviation = 0.0

                for (frame in rep) {
                    val avgElbow = (frame.elbowAngle + frame.rightElbowAngle) / 2.0
                    if (avgElbow > maxElbow) maxElbow = avgElbow
                    if (avgElbow < minElbow) minElbow = avgElbow
                    val asymmetry = kotlin.math.abs(frame.elbowAngle - frame.rightElbowAngle)
                    if (asymmetry > maxAsymmetry) maxAsymmetry = asymmetry
                    backAngleSum += frame.backAngle
                    val backDeviation = kotlin.math.abs(frame.backAngle - firstBackAngle)
                    if (backDeviation > maxBackDeviation) maxBackDeviation = backDeviation
                }

                val avgBackAngle = backAngleSum / rep.size
                val romDegrees = maxElbow - minElbow

                json.append("\"rep_summary\":{")
                json.append("\"max_elbow_angle\":${"%.2f".format(maxElbow)},")
                json.append("\"min_elbow_angle\":${"%.2f".format(minElbow)},")
                json.append("\"rom_degrees\":${"%.2f".format(romDegrees)},")
                json.append("\"max_left_right_asymmetry\":${"%.2f".format(maxAsymmetry)},")
                json.append("\"avg_back_angle\":${"%.2f".format(avgBackAngle)},")
                // Curl-specific rep summary (left elbow only, serialization-time only)
                var maxCurlElbow = Double.NEGATIVE_INFINITY
                var minCurlElbow = Double.POSITIVE_INFINITY
                val repAngVelocities = mutableListOf<Double>()
                for (k in rep.indices) {
                    val f = rep[k]
                    if (f.elbowAngle > maxCurlElbow) maxCurlElbow = f.elbowAngle
                    if (f.elbowAngle < minCurlElbow) minCurlElbow = f.elbowAngle
                    val av = if (k == 0) 0.0 else {
                        val dtMs = f.timestamp - rep[k - 1].timestamp
                        if (dtMs == 0L) 0.0 else (f.elbowAngle - rep[k - 1].elbowAngle) / dtMs * 1000.0
                    }
                    repAngVelocities.add(av)
                }
                val curlRomDegrees = if (maxCurlElbow == Double.NEGATIVE_INFINITY) 0.0 else maxCurlElbow - minCurlElbow
                val repDurationMs = rep.last().timestamp - rep.first().timestamp
                val avgVel = repAngVelocities.average()
                val motionSmoothness = if (repAngVelocities.isEmpty()) 0.0 else repAngVelocities.sumOf { v -> (v - avgVel) * (v - avgVel) } / repAngVelocities.size

                json.append("\"max_back_deviation\":${"%.2f".format(maxBackDeviation)},")
                json.append("\"curl_rom_degrees\":${"%.2f".format(curlRomDegrees)},")
                json.append("\"rep_duration_ms\":$repDurationMs,")
                json.append("\"motion_smoothness\":${"%.2f".format(motionSmoothness)}")
                json.append("}")
            }

            json.append("}")

            if (i != reps.size - 1) json.append(",")
        }

        json.append("]}")

        return json.toString()
    }
}
