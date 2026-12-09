package com.repai.dataset.armcheck

import com.google.gson.FieldNamingPolicy
import com.google.gson.GsonBuilder

/** A declaration by the user, never an automatic camera-view verification. */
enum class CurlCoachSetup { COUNT_ONLY, USER_CONFIRMED_SIDE_VIEW }

data class CurlCoachFrame(val observation: ArmObservation, val qualityIssue: String?)
data class CurlCoachRep(
    val sessionId: String, val activeArm: String,
    val returned: CurlReturnAssessment, val measurements: CurlCycleMeasurements?,
    val assessment: CurlFormResult, val learned: CurlLearnedRepResult? = null,
    val ruleAssessment: CurlFormResult? = null, val coachingPolicyId: String? = null
)
data class CurlCoachStep(
    val count: Int, val armed: Boolean, val qualityIssue: String?,
    val pendingReturn: Boolean, val finalized: List<CurlCoachRep>
)
data class CurlCoachRecord(
    val schemaVersion: String = "curl-coach-v1",
    val sessionId: String, val activeArm: String, val startedAtEpochMs: Long,
    val device: Map<String, String>, val setup: CurlCoachSetup,
    val viewVerification: String = "user_declaration_only_no_automatic_view_verification",
    val assessmentMethod: String = "provisional_rules_not_trained_form_classifier",
    val countMethod: String = "curl_cycle_observer_v1",
    val featureVersion: String = "upright-pixel-angles-v1-not-legacy-compatible",
    val returnAssessmentVersion: String = "explicit-finish-local-stability-v2",
    val poseModel: String = "pose_landmarker_lite.task", val poseLibrary: String = "0.10.14",
    val observerConfig: CurlCycleObserverConfig, val formProfile: CurlFormProfile,
    val targetReps: Int = 8, val targetSampleIntervalMs: Int = 83,
    val endReason: String, val finishedAtModelTimestampMs: Long,
    val detectedReps: Int, val unfinishedCycleAtEnd: Boolean,
    val observations: List<CurlCycleObservation>, val reps: List<CurlCoachRep>,
    val frames: List<CurlCoachFrame>,
    val learnedModel: CurlLearnedModelInfo? = null, val learnedModelLoadIssue: String? = null,
    val coachingPolicyId: String? = null,
    val speechAttempts: List<CurlSpeechAttempt> = emptyList(),
    val speechEvidence: String = "dispatch_attempts_only_no_playback_confirmation",
    val video: CurlVideoInfo? = null,
    val videoIssue: String? = null,
    val videoFailure: CurlVideoFailure? = null
)

/** Owns one physical arm and capture stream for its entire lifetime.
 * Counting observes movements; it does not label them correct. Eight is a target,
 * not a stop signal: the final return can continue after its initial endpoint.
 */
class CurlCoachSession(
    val side: ActiveArm, val id: String, private val epochMs: Long,
    device: Map<String, String>, val setup: CurlCoachSetup = CurlCoachSetup.COUNT_ONLY,
    private val observerConfig: CurlCycleObserverConfig = CurlCycleObserverConfig(),
    private val formProfile: CurlFormProfile = CurlFormProfile(),
    private val learnedModels: CurlLearnedModels? = null,
    private val learnedModelLoadIssue: String? = null,
    private val coachingMode: CurlCoachingMode = CurlCoachingMode.RULES_WITH_MODEL_LOGGING
) {
    private val device = device.toMap()
    private val pending = CurlPendingReturn(observerConfig)
    private val assessor = CurlFormAssessor(formProfile)
    private val frames = mutableListOf<CurlCoachFrame>()
    private val events = mutableListOf<CurlCycleObservation>()
    private val reps = mutableListOf<CurlCoachRep>()
    private val speechAttempts = mutableListOf<CurlSpeechAttempt>()
    private val agreement = coachingMode == CurlCoachingMode.MODEL_RULE_AGREEMENT
    private val learnedParticipates = agreement && setup == CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW && learnedModels != null
    private val policyId = if (agreement) CurlCoachingPolicy.ID else null
    private var lastTimedObservation: ArmObservation? = null
    private var finished: CurlCoachRecord? = null
    val repCount: Int get() = pending.observedCompletedCycles
    val frameCount: Int get() = frames.size
    val isArmed: Boolean get() = pending.isArmed

    fun append(input: ArmObservation): CurlCoachStep {
        check(finished == null) { "Recording has ended." }
        check(frames.size < 2200) { "Recording frame limit reached." }
        val observation = input.copy(landmarks = input.landmarks.toList())
        val quality = ArmGeometry.qualityIssue(observation.landmarks, side)
        val step = pending.advance(observation.timestampMs, side.elbow(observation.pixelScaledAngles), quality)
        frames += CurlCoachFrame(observation, pending.lastInputIssue ?: quality)
        if (observation.timestampMs >= 0 && (lastTimedObservation == null ||
                observation.timestampMs > lastTimedObservation!!.timestampMs)) lastTimedObservation = observation
        step.observedCycle?.let(events::add)
        val assessed = assess(step.finalized)
        return CurlCoachStep(repCount, isArmed, pending.lastInputIssue ?: quality, pending.hasPendingReturn, assessed)
    }

    private fun assess(returns: List<CurlReturnAssessment>): List<CurlCoachRep> = returns.map { returned ->
        check(reps.none { it.returned.cycleId == returned.cycleId }) { "Duplicate cycle assessment." }
        // Use the RESOLVED return end, including lowering beyond the observer's
        // provisional end. Do not truncate to observedCycle.endMs.
        val measurements = returned.returnTimestampMs?.let { end ->
            val accumulator = CurlRepMeasurements(side, observerConfig.maximumFrameGapMs)
            accumulator.start()
            frames.filter { it.observation.timestampMs in returned.observedCycle.startMs..end }
                .forEach { accumulator.append(it.observation, it.qualityIssue) }
            accumulator.finish(true)
        }
        val view = if (setup == CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW)
            CurlAssessmentView.SUPPORTED_SIDE_VIEW else CurlAssessmentView.UNVERIFIED
        // SUPPORTED here is conditional on the setup declaration, not a detected
        // property. The record and UI retain that distinction explicitly.
        val rules = assessor.assess(side, returned, measurements, view)
        val learned = learnedModels?.evaluate(id,side,returned,frames.map { it.observation },
            setup == CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW)?.copy(controlsSpokenFeedback = learnedParticipates)
        val decision = if (agreement) CurlCoachingPolicy.assess(id, side, returned, rules, learned,
            learnedModels?.info, setup == CurlCoachSetup.USER_CONFIRMED_SIDE_VIEW) else rules
        CurlCoachRep(id, side.wireName, returned, measurements, decision, learned,
            if (agreement) rules else null, policyId).also(reps::add)
    }

    fun appendSpeechAttempt(attempt: CurlSpeechAttempt): Boolean {
        if (finished != null || attempt.sessionId != id || attempt.requestedAtElapsedRealtimeMs < 0 ||
            speechAttempts.size >= 2200 || attempt.outcome !in setOf("queued_by_tts", "tts_rejected", "voice_off", "voice_unavailable", "ui_inactive")) return false
        val valid = when (attempt.cue.kind) {
            CurlVoiceCueKind.FORM_CORRECTION -> reps.any {
                it.returned.cycleId == attempt.cue.cycleId && it.assessment.correction == attempt.cue.text
            }
            CurlVoiceCueKind.TARGET_REACHED -> repCount >= 8 && attempt.cue.cycleId == null &&
                attempt.cue.text == "Eight reached. Finish lowering, hold your arm down, then tap Finish."
        }
        if (!valid) return false
        speechAttempts += attempt
        return true
    }

    /** elapsedRealtimeMs is read NOW, never copied from the last frame. Camera
     * timestamps can use a different clock origin; translate only elapsed delay.
     */
    private fun modelTimeAt(elapsedRealtimeMs: Long): Long {
        val last = lastTimedObservation
        return if (last == null) 0L else last.timestampMs +
            (elapsedRealtimeMs - last.receivedElapsedRealtimeMs).coerceAtLeast(0)
    }

    fun finishState(elapsedRealtimeMs: Long): CurlFinishState = pending.finishState(modelTimeAt(elapsedRealtimeMs))

    fun finish(reason: String, elapsedRealtimeMs: Long): CurlCoachRecord {
        finished?.let { return it }
        val now = modelTimeAt(elapsedRealtimeMs)
        val end = when (reason) {
            "manual_finish" -> CurlSetEnd.EXPLICIT_SET_END
            "time_limit", "frame_limit" -> CurlSetEnd.AUTOMATIC_STOP
            else -> CurlSetEnd.INTERRUPTED
        }
        val step = pending.finish(now, end)
        step.observedCycle?.let(events::add)
        assess(step.finalized)
        check(reps.size == repCount) { "Each observed rep needs a final outcome, including unknown." }
        return CurlCoachRecord(schemaVersion = if (agreement) "curl-coach-v2" else "curl-coach-v1",
            sessionId = id, activeArm = side.wireName, startedAtEpochMs = epochMs,
            device = device, setup = setup, observerConfig = observerConfig, formProfile = formProfile,
            assessmentMethod = if (agreement) "experimental_trained_model_and_rule_agreement"
                else if (learnedModels == null) "provisional_rules_not_trained_form_classifier"
                else "provisional_rules_with_separate_experimental_trained_logging",
            endReason = reason, finishedAtModelTimestampMs = now, detectedReps = repCount,
            unfinishedCycleAtEnd = step.observedCycle?.status == CurlCycleObservationStatus.INCOMPLETE,
            observations = events.toList(), reps = reps.toList(), frames = frames.toList(),
            learnedModel = learnedModels?.info?.let { if (learnedParticipates) it.copy(
                mode = CurlCoachingPolicy.RUNTIME_MODE, controlsSpokenFeedback = true) else it },
            learnedModelLoadIssue = learnedModelLoadIssue, coachingPolicyId = policyId,
            speechAttempts = speechAttempts.toList()).also { finished = it }
    }
}

object CurlCoachJson {
    private val gson = GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
        .serializeNulls().create()
    fun encode(record: CurlCoachRecord): String = gson.toJson(record)
    fun decode(json: String): CurlCoachRecord = gson.fromJson(json, CurlCoachRecord::class.java).also {
        require(it.schemaVersion in setOf("curl-coach-v1", "curl-coach-v2")) { "Unknown saved set format." }
        require(ActiveArm.entries.any { arm -> arm.wireName == it.activeArm }) { "Unknown working arm." }
        require(it.setup in CurlCoachSetup.entries) { "Missing saved setup." }
        require(it.detectedReps >= 0 && it.reps.size == it.detectedReps) { "Incomplete saved set." }
    }
}

object CurlCoachPresentation {
    fun finishGuidance(state: CurlFinishState): String = when (state) {
        CurlFinishState.READY -> "Last lowering is steady. Tap Finish when done."
        CurlFinishState.SETTLE_RETURN -> "Finish lowering, then hold still briefly before Finish."
        CurlFinishState.TRACKING_UNAVAILABLE -> "Keep your selected arm visible before Finish."
        CurlFinishState.UNFINISHED_MOVEMENT -> "Movement unfinished. Finish now leaves it out of the count."
        CurlFinishState.NO_PENDING_RETURN -> "Tap Finish when your set is done."
        CurlFinishState.FINISHED -> "Set finished."
    }

    fun summary(record: CurlCoachRecord): String {
        fun issueLine(name: String, pick: (CurlFormResult) -> CurlIssueResult): String {
            val issues = record.reps.map { pick(it.assessment).state }
            val checked = issues.count { it != CurlIssueState.UNKNOWN }
            val flagged = issues.count { it == CurlIssueState.PRESENT }
            return "$name: $flagged flagged / $checked assessed; ${issues.size - checked} not assessed."
        }
        val lines = mutableListOf("${record.detectedReps} / ${record.targetReps} reps detected · ${record.activeArm} arm")
        if (record.setup == CurlCoachSetup.COUNT_ONLY) lines += "Count-only set. Form coaching was off."
        else if (record.coachingPolicyId != null && record.learnedModel == null)
            lines += "Form coaching was unavailable. Rep counting remained on."
        else {
            lines += issueLine("Incomplete straightening") { it.incompleteExtension }
            lines += issueLine("Upper-arm movement") { it.elbowMovement }
            val extension = record.reps.count { it.assessment.incompleteExtension.state == CurlIssueState.PRESENT }
            val movement = record.reps.count { it.assessment.elbowMovement.state == CurlIssueState.PRESENT }
            lines += when {
                extension > 0 -> "Next set: lower the weight a little further with control."
                movement > 0 -> "Next set: keep your upper arm steady by your side."
                record.reps.none { it.assessment.incompleteExtension.state != CurlIssueState.UNKNOWN ||
                    it.assessment.elbowMovement.state != CurlIssueState.UNKNOWN } -> "No reps had enough evidence for form feedback."
                else -> "No correction to report from the assessed reps."
            }
            lines += "Feedback assumes the fixed side view you confirmed. Turning can distort it. Not assessed means insufficient or uncertain evidence."
        }
        if (record.unfinishedCycleAtEnd) lines += "An unfinished movement was not added to the count."
        if (record.endReason != "manual_finish") lines += "Set stopped automatically or was interrupted; the final return may be unassessed."
        lines += "Prototype checks two errors only; this is not an overall form score."
        if (record.coachingPolicyId == null && record.learnedModel != null)
            lines += "Dataset-trained checks were also saved for testing. Spoken corrections still use the existing coach."
        else if (record.coachingPolicyId == null && record.learnedModelLoadIssue != null)
            lines += "The additional trained checks were unavailable for this set."
        return lines.joinToString("\n\n")
    }
}
