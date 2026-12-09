package com.repai.dataset.armcheck

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import com.repai.dataset.rep.CurlRepDetector
import kotlin.math.acos
import kotlin.math.hypot

enum class ActiveArm(val wireName: String, val joints: List<Int>) {
    LEFT("left", listOf(11, 13, 15, 23)),
    RIGHT("right", listOf(12, 14, 16, 24));

    fun elbow(angles: ArmAngles): Double? = if (this == LEFT) angles.leftElbow else angles.rightElbow
}

data class LandmarkSample(
    val index: Int, val x: Double?, val y: Double?, val z: Double?,
    val visibility: Double?, val presence: Double?
)

data class ArmAngles(
    val leftElbow: Double?, val rightElbow: Double?,
    val leftShoulder: Double?, val rightShoulder: Double?
)

data class FrameGeometry(
    val sourceWidth: Int, val sourceHeight: Int, val sourceRotationDegrees: Int,
    val processedWidth: Int, val processedHeight: Int
)

data class ArmObservation(
    val timestampMs: Long, val sourceImageTimestampNs: Long,
    val receivedElapsedRealtimeMs: Long, val geometry: FrameGeometry,
    val landmarks: List<LandmarkSample>, val normalizedAngles: ArmAngles,
    val pixelScaledAngles: ArmAngles
)

object ArmGeometry {
    fun angles(points: List<LandmarkSample>, width: Double = 1.0, height: Double = 1.0): ArmAngles {
        val byId = points.associateBy { it.index }
        fun angle(a: Int, b: Int, c: Int): Double? {
            val pa = byId[a] ?: return null
            val pb = byId[b] ?: return null
            val pc = byId[c] ?: return null
            val ax = pa.x ?: return null; val ay = pa.y ?: return null
            val bx = pb.x ?: return null; val by = pb.y ?: return null
            val cx = pc.x ?: return null; val cy = pc.y ?: return null
            if (!listOf(ax, ay, bx, by, cx, cy, width, height).all { it.isFinite() } || width <= 0 || height <= 0) return null
            val ux = (ax - bx) * width; val uy = (ay - by) * height
            val vx = (cx - bx) * width; val vy = (cy - by) * height
            val denominator = hypot(ux, uy) * hypot(vx, vy)
            if (denominator < 1e-10) return null
            return Math.toDegrees(acos(((ux * vx + uy * vy) / denominator).coerceIn(-1.0, 1.0)))
        }
        return ArmAngles(angle(11, 13, 15), angle(12, 14, 16), angle(23, 11, 13), angle(24, 12, 14))
    }

    fun qualityIssue(points: List<LandmarkSample>, side: ActiveArm): String? {
        val byId = points.associateBy { it.index }
        for (id in side.joints) {
            val p = byId[id] ?: return "selected_arm_not_visible"
            val x = p.x; val y = p.y; val visibility = p.visibility
            if (x == null || y == null || !x.isFinite() || !y.isFinite() || x !in 0.0..1.0 || y !in 0.0..1.0) return "selected_arm_out_of_frame"
            if (visibility == null || !visibility.isFinite() || visibility < 0.5) return "selected_arm_visibility_low"
            if (p.presence != null && (!p.presence.isFinite() || p.presence < 0.5)) return "selected_arm_presence_low"
        }
        return null
    }
}

data class CounterStep(val total: Int, val completed: Boolean, val active: Boolean, val smoothedElbow: Double?, val qualityIssue: String?)

/** Routes the selected arm into the original detector without changing raw sides. */
class SelectedArmCounter(val side: ActiveArm) {
    private val detector = CurlRepDetector()
    private val smoothing = ArrayDeque<Double>()
    private var previousAngle: Double? = null
    private var movementFrames = 0
    private var movementStarted = false
    private var lastTimestamp: Long? = null
    var total = 0
        private set

    private fun discardUnfinished() {
        detector.reset()
        smoothing.clear()
        previousAngle = null
        movementFrames = 0
        movementStarted = false
    }

    fun advance(timestampMs: Long, angles: ArmAngles, issue: String? = null): CounterStep {
        val previousTime = lastTimestamp
        if (previousTime != null && timestampMs <= previousTime) return CounterStep(total, false, detector.isRepActive(), null, "non_increasing_timestamp")
        lastTimestamp = timestampMs
        if (previousTime != null && timestampMs - previousTime > 500) discardUnfinished()
        val selected = side.elbow(angles)
        if (issue != null || selected == null || !selected.isFinite() || selected !in 0.0..180.0) {
            discardUnfinished()
            return CounterStep(total, false, false, null, issue ?: "invalid_selected_angle")
        }
        smoothing.addLast(selected)
        if (smoothing.size > 5) smoothing.removeFirst()
        val smooth = smoothing.average()
        val previous = previousAngle
        if (!movementStarted) {
            movementFrames = if (previous != null && kotlin.math.abs(smooth - previous) > 1.5) movementFrames + 1 else 0
            if (movementFrames >= 3) movementStarted = true
        }
        previousAngle = smooth
        val phase = when { smooth < 80 -> "up"; smooth > 140 -> "down"; else -> "mid" }
        // The legacy detector's argument is named leftElbowAngle but represents
        // its sole motion input. Only this adapter maps the selected physical arm.
        val other = if (side == ActiveArm.LEFT) angles.rightElbow else angles.leftElbow
        val completed = detector.processFrame(phase, -1.0, smooth, other ?: Double.NaN)
        detector.syncMovementStart(movementStarted)
        if (completed) total++
        return CounterStep(total, completed, detector.isRepActive(), smooth, null)
    }

    fun isActive(): Boolean = detector.isRepActive()
    fun isArmed(): Boolean = detector.hasArmedInitialPosition()
    // Deliberately never call finalizeSession(): Stop must not count a partial rep.
}

data class DiagnosticFrame(val observation: ArmObservation, val counting: CounterStep)

data class ArmCheckRecord(
    val schemaVersion: String = "arm-check-v1",
    val sessionId: String,
    val participantId: String = "participant_001",
    val activeArm: String,
    val intendedLabel: String = "normal_test_unverified",
    val startedAtEpochMs: Long,
    val device: Map<String, String>,
    val featureVersion: String = "upright-pixel-angles-v1-diagnostic-not-legacy-compatible",
    val poseModel: String = "pose_landmarker_lite.task",
    val poseLibrary: String = "0.10.14",
    val targetReps: Int = 8,
    val targetSampleIntervalMs: Int = 83,
    val endReason: String,
    val detectedReps: Int,
    val unfinishedCycleAtEnd: Boolean,
    val frames: List<DiagnosticFrame>
)

class ArmCheckSession(val side: ActiveArm, val id: String, private val epochMs: Long, private val device: Map<String, String>) {
    private val counter = SelectedArmCounter(side)
    private val frames = mutableListOf<DiagnosticFrame>()
    private var finished: ArmCheckRecord? = null
    val repCount: Int get() = counter.total
    val frameCount: Int get() = frames.size
    val isArmed: Boolean get() = counter.isArmed()

    fun append(observation: ArmObservation): CounterStep {
        check(finished == null) { "Recording has ended." }
        check(frames.size < 2200) { "Recording frame limit reached." }
        val issue = ArmGeometry.qualityIssue(observation.landmarks, side)
        val step = counter.advance(observation.timestampMs, observation.pixelScaledAngles, issue)
        frames.add(DiagnosticFrame(observation, step))
        return step
    }

    fun finish(reason: String): ArmCheckRecord {
        finished?.let { return it }
        return ArmCheckRecord(sessionId = id, activeArm = side.wireName, startedAtEpochMs = epochMs,
            device = device, endReason = reason, detectedReps = counter.total,
            unfinishedCycleAtEnd = counter.isActive(), frames = frames.toList()).also { finished = it }
    }
}

object ArmCheckJson {
    private val gson = GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).serializeNulls().create()
    fun encode(record: ArmCheckRecord): String = gson.toJson(record)
}
