package com.repai.dataset.armcheck

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.hypot

enum class SquatSide(val wireName: String, val joints: List<Int>) {
    LEFT("left", listOf(23, 25, 27)), RIGHT("right", listOf(24, 26, 28))
}

data class SquatObservation(
    val timestampMs: Long, val sourceImageTimestampNs: Long, val receivedElapsedRealtimeMs: Long,
    val geometry: FrameGeometry, val landmarks: List<LandmarkSample>,
    val conversionMs: Long = 0, val inferenceMs: Long = 0, val delegate: String = "CPU"
)
data class SquatLegMeasurement(val kneeDegrees: Double?, val confidence: Double, val issue: String?)
data class SquatDepthInput(
    val feature: Double?, val eligible: Boolean, val reasons: List<String>,
    val samples: Int, val reliableSamples: Int, val maximumReliableGapMs: Long,
    val reliableBottomSamples: Int
)

data class SquatCoachLive(val recording: Boolean, val count: Int, val armed: Boolean,
    val active: Boolean, val issue: String?, val latest: SquatCoachRep?, val latestReceivedAtMs: Long,
    val elapsedMs: Long, val modelAvailable: Boolean, val sessionId: String?,
    val depthReference: SquatReferenceLive?=null, val legConfidence: Double=0.0,
    val legReady: Boolean=false, val trackedSide: SquatSide?=null)

object SquatCoachSettings {
    const val FEATURE = "selected_leg_pixel_knee_p10_over_complete_rep"
    const val MINIMUM_JOINT_CONFIDENCE = .8
    const val MINIMUM_RELIABLE_FRACTION = .9
    const val MINIMUM_RELIABLE_SAMPLES = 8
    const val MAXIMUM_RELIABLE_GAP_MS = 400L
    const val BOTTOM_NEIGHBOURHOOD_MS = 200L
    const val MINIMUM_RELIABLE_BOTTOM_SAMPLES = 3
    // Signal settings only; none prescribes an anatomically correct depth.
    val observer = CurlCycleObserverConfig(minimumFlexionTravelDegrees = 20.0,
        minimumExtensionTravelDegrees = 15.0, reversalHysteresisDegrees = 6.0,
        directionConfirmationMs = 150, endpointStableMs = 300, endpointToleranceDegrees = 3.0,
        minimumCycleDurationMs = 700, maximumCycleDurationMs = 8000,
        maximumFrameGapMs = 400, smoothingTimeConstantMs = 100.0,
        maximumAngularSpeedDegreesPerSecond = 600.0)
}

object SquatGeometry {
    fun measure(frame: SquatObservation, side: SquatSide): SquatLegMeasurement {
        val points = frame.landmarks.associateBy { it.index }
        val selected = side.joints.map { points[it] }
        if (selected.any { it == null }) return SquatLegMeasurement(null, 0.0, "missing_leg_landmarks")
        val joints = selected.filterNotNull()
        if (joints.any { p -> listOf(p.x, p.y, p.visibility, p.presence).any { it == null || !it.isFinite() || it !in 0.0..1.0 } })
            return SquatLegMeasurement(null, 0.0, "invalid_leg_landmarks")
        val width = frame.geometry.processedWidth.toDouble()
        val height = frame.geometry.processedHeight.toDouble()
        if (width <= 0 || height <= 0) return SquatLegMeasurement(null, 0.0, "invalid_geometry")
        val (hip, knee, ankle) = joints
        val ax = (hip.x!!-knee.x!!)*width; val ay = (hip.y!!-knee.y!!)*height
        val bx = (ankle.x!!-knee.x!!)*width; val by = (ankle.y!!-knee.y!!)*height
        val denominator = hypot(ax, ay)*hypot(bx, by)
        val confidence = joints.minOf { minOf(it.visibility!!, it.presence!!) }
        if (denominator <= 1e-9) return SquatLegMeasurement(null, confidence, "degenerate_leg_geometry")
        val angle = Math.toDegrees(acos(((ax*bx+ay*by)/denominator).coerceIn(-1.0, 1.0)))
        return SquatLegMeasurement(angle, confidence, if (confidence < .5) "leg_not_reliable_for_counting" else null)
    }
}

object SquatDepthInputAdapter {
    fun extract(frames: List<SquatObservation>, event: CurlCycleObservation, side: SquatSide): SquatDepthInput {
        fun unavailable(reason: String) = SquatDepthInput(null, false, listOf(reason), 0, 0, 0, 0)
        if (event.status != CurlCycleObservationStatus.COMPLETED) return unavailable("cycle_not_completed")
        val window = frames.filter { it.timestampMs in event.startMs..event.endMs }
        if (window.size < 2 || window.first().timestampMs != event.startMs || window.last().timestampMs != event.endMs)
            return unavailable("cycle_bounds_not_observed")
        if (window.zipWithNext().any { (a,b) -> b.timestampMs <= a.timestampMs }) return unavailable("invalid_observation_times")
        if (window.map { it.geometry.processedWidth to it.geometry.processedHeight }.distinct().size != 1)
            return unavailable("geometry_changed")
        val measurements = window.map { SquatGeometry.measure(it, side) }
        val good = measurements.map { it.issue == null && it.confidence >= SquatCoachSettings.MINIMUM_JOINT_CONFIDENCE }
        val reliable = good.count { it }
        val reasons = mutableListOf<String>()
        if (reliable < SquatCoachSettings.MINIMUM_RELIABLE_SAMPLES) reasons += "too_few_reliable_samples"
        if (reliable.toDouble()/window.size < SquatCoachSettings.MINIMUM_RELIABLE_FRACTION) reasons += "low_reliable_fraction"
        val reliableTimes = window.filterIndexed { index, _ -> good[index] }.map { it.timestampMs }
        val times = listOf(event.startMs) + reliableTimes + event.endMs
        val gap = times.zipWithNext().maxOf { (a,b) -> b-a }
        if (gap > SquatCoachSettings.MAXIMUM_RELIABLE_GAP_MS) reasons += "reliable_tracking_gap"
        val bottomSamples = window.indices.count { good[it] && abs(window[it].timestampMs-event.flexionPeakMs) <= SquatCoachSettings.BOTTOM_NEIGHBOURHOOD_MS }
        if (bottomSamples < SquatCoachSettings.MINIMUM_RELIABLE_BOTTOM_SAMPLES) reasons += "bottom_not_reliably_observed"
        val feature = if (reasons.isEmpty()) SquatDepthMath.percentile10(measurements.filterIndexed { i,_ -> good[i] }.map { it.kneeDegrees!! }) else null
        return SquatDepthInput(feature, reasons.isEmpty() && feature != null, reasons,
            window.size, reliable, gap, bottomSamples)
    }
}

data class SquatCoachRep(val number: Int, val motion: CurlCycleObservation,
    val input: SquatDepthInput, val result: SquatDepthScore,
    val referenceDecision: SquatReferenceDecision?=null,
    val referenceFreeDecision: SquatReferenceFreeDecision?=null)
data class SquatSpeechAttempt(val sessionId: String, val kind: String, val text: String,
    val repNumber: Int?, val elapsedRealtimeMs: Long, val outcome: String)
data class SquatCoachRecord(
    val schemaVersion: String = "squat-coach-v1", val exercise: String = "squat_depth",
    val sessionId: String, val side: String, val startedAtEpochMs: Long,
    val device: Map<String,String>, val sideViewConfirmed: Boolean,
    val viewVerification: String = "user_declaration_only", val targetReps: Int = 8,
    val observerConfig: CurlCycleObserverConfig = SquatCoachSettings.observer,
    val featureVersion: String = SquatCoachSettings.FEATURE,
    val model: SquatModelInfo?, val modelLoadIssue: String?, val endReason: String,
    val detectedReps: Int, val observations: List<CurlCycleObservation>, val reps: List<SquatCoachRep>,
    val frames: List<SquatObservation>, val speechAttempts: List<SquatSpeechAttempt>,
    val video: CurlVideoInfo? = null, val videoIssue: String? = null,
    val videoFailure: CurlVideoFailure? = null, val videoFramesDropped: Int = 0,
    val referenceModel: SquatReferenceModelInfo?=null,
    val depthReference: SquatReferenceSnapshot?=null,
    val referenceAttempts: List<SquatReferenceAttempt>?=null,
    val assessmentClosedAtMs: Long?=null,
    val depthRule: SquatDepthRuleInfo?=null,
    val motionValidation: SquatMotionGuardInfo?=null
)

class SquatCoachSession(val id: String, val side: SquatSide, private val epochMs: Long,
    private val device: Map<String,String>, private val viewConfirmed: Boolean,
    private val model: SquatModelBundle?, private val modelIssue: String?) {
    private val observer = CurlCycleObserver(SquatCoachSettings.observer)
    private val frames = mutableListOf<SquatObservation>()
    private val events = mutableListOf<CurlCycleObservation>()
    private val reps = mutableListOf<SquatCoachRep>()
    private val speech = mutableListOf<SquatSpeechAttempt>()
    private var finished: SquatCoachRecord? = null
    val count get() = reps.size
    val frameCount get() = frames.size
    val armed get() = observer.isArmed
    val active get() = observer.isActive
    val issue get() = observer.lastInputIssue
    val latest get() = reps.lastOrNull()

    fun append(input: SquatObservation) {
        check(finished == null)
        check(frames.size < 1800)
        val frame = input.copy(landmarks = input.landmarks.toList())
        frames += frame
        val measured = SquatGeometry.measure(frame, side)
        observer.advance(frame.timestampMs, measured.kneeDegrees, measured.issue)?.let { event ->
            events += event
            if (event.status == CurlCycleObservationStatus.COMPLETED) {
                val feature = SquatDepthInputAdapter.extract(frames, event, side)
                val result = when {
                    !viewConfirmed -> SquatDepthScore(SquatDepthState.UNKNOWN, null, "side_view_not_confirmed")
                    model == null -> SquatDepthScore(SquatDepthState.UNKNOWN, null, "model_unavailable")
                    else -> SquatDepthMath.assess(feature.feature, feature.eligible, model.parameters)
                }
                reps += SquatCoachRep(reps.size+1, event, feature, result)
            }
        }
    }

    fun noteSpeech(attempt: SquatSpeechAttempt) {
        if (finished == null && attempt.sessionId == id) speech += attempt
    }

    fun finish(reason: String): SquatCoachRecord {
        finished?.let { return it }
        observer.finish()?.let(events::add)
        return SquatCoachRecord(sessionId=id, side=side.wireName, startedAtEpochMs=epochMs,
            device=device.toMap(), sideViewConfirmed=viewConfirmed, model=model?.info,
            modelLoadIssue=modelIssue, endReason=reason, detectedReps=count,
            observations=events.toList(), reps=reps.toList(), frames=frames.toList(),
            speechAttempts=speech.toList()).also { finished=it }
    }
}

object SquatCoachJson {
    private val gson = GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).serializeNulls().create()
    fun encode(record: SquatCoachRecord): String = gson.toJson(record)
    fun decode(json: String): SquatCoachRecord = gson.fromJson(json, SquatCoachRecord::class.java).also {
        require(it.schemaVersion in setOf("squat-coach-v1","squat-coach-v2","squat-coach-v3") && it.exercise=="squat_depth")
        require(it.sessionId.matches(Regex("squat_(left|right)_[0-9]+_[a-zA-Z0-9-]+")))
        require(it.frames.size<=1800 && it.detectedReps>=0)
        require(it.side in setOf("left","right") && it.detectedReps==it.reps.size)
        require(it.reps.withIndex().all { (index,rep) -> rep.number==index+1 &&
            rep.motion.status==CurlCycleObservationStatus.COMPLETED && rep.result.reason.isNotBlank() })
        val setup=if(it.schemaVersion=="squat-coach-v2") requireNotNull(it.referenceAttempts).size else 0
        require(it.observations.count { event -> event.status==CurlCycleObservationStatus.COMPLETED }==it.detectedReps+setup)
        if(it.schemaVersion=="squat-coach-v2") requireNotNull(it.depthReference)
        if(it.schemaVersion=="squat-coach-v3") {
            require(it.featureVersion==SquatReferenceFreeDepth.FEATURE && it.depthRule==SquatReferenceFreeDepth.info)
            require(it.detectedReps<=8 && it.depthReference==null && it.referenceAttempts.isNullOrEmpty())
            require(it.reps.all { rep -> rep.referenceFreeDecision?.result==rep.result && rep.result.uncalibratedScore==null })
        }
        if(it.motionValidation!=null) require(it.schemaVersion=="squat-coach-v3" && it.motionValidation==SquatMotionGuard.info)
    }
}
