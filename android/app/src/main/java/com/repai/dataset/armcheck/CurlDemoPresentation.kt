package com.repai.dataset.armcheck

import java.util.Locale

/** Presentation only: none of these values change detector state or form labels. */
object CurlDemoPresentation {
    fun time(milliseconds: Long): String {
        val seconds = milliseconds.coerceAtLeast(0) / 1000
        return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
    }

    fun guidance(side: ActiveArm?, issue: String?, otherArmVisible: Boolean, recording: Boolean, armed: Boolean): String {
        if (side == null) return "Choose the arm you will curl with."
        val name = side.wireName
        if (issue != null) return if (otherArmVisible) {
            "${name.replaceFirstChar { it.uppercase() }} arm unclear. Check your arm selection or turn your $name side toward the camera."
        } else "Show your $name shoulder, elbow, hand and hip. Counting waits for a clear view."
        if (!recording) return "${name.replaceFirstChar { it.uppercase() }} arm visible. Keep this side toward the camera."
        if (!armed) return "Hold your working arm down briefly to begin."
        return "Tracking your $name arm. Curl, then lower your arm."
    }

    fun summary(record: ArmCheckRecord): String {
        val span = if (record.frames.size >= 2)
            record.frames.last().observation.timestampMs - record.frames.first().observation.timestampMs else 0
        val unclear = record.frames.count { it.counting.qualityIssue != null }
        val gaps = record.frames.zipWithNext().count { (a, b) -> b.observation.timestampMs - a.observation.timestampMs > 500 }
        val tracking = when {
            record.frames.isEmpty() -> "No tracking samples saved."
            unclear == 0 && gaps == 0 -> "Working arm stayed visible."
            else -> "Tracking was interrupted. Check arm selection and camera position for your next set."
        }
        val ending = when (record.endReason) {
            "eight_detected_reps" -> "Eight-rep target reached."
            "manual_finish" -> "Set ended manually."
            "app_backgrounded", "app_closed" -> "Set ended when the app left the screen."
            "time_limit", "frame_limit" -> "Recording limit reached."
            "processing_error" -> "Tracking stopped because of an error."
            else -> "Set ended."
        }
        return "${record.detectedReps} / ${record.targetReps} reps detected\n" +
            "${record.activeArm.replaceFirstChar { it.uppercase() }} arm  ·  Recorded time ${time(span)}\n\n" +
            "$ending\n$tracking\n\nSaved on this phone.\nForm assessment is not included in this demo."
    }
}
