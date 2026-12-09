package com.repai.dataset.armcheck

enum class CurlVoiceCueKind { FORM_CORRECTION, TARGET_REACHED }
data class CurlVoiceCue(val kind: CurlVoiceCueKind, val cycleId: Int?, val text: String)
/** Dispatch evidence only: queued by TTS does not mean played or heard. */
data class CurlSpeechAttempt(val sessionId: String, val cue: CurlVoiceCue,
    val requestedAtElapsedRealtimeMs: Long, val outcome: String, val ttsResult: Int?)

/** One instance per set; consumes FINAL coaching assessments, never raw rules. */
class CurlSpeechPolicy {
    private var boundSession: String? = null
    private var lastCycle: Int? = null
    private var lastCorrection: String? = null
    private var lastCorrectionAt = 0L
    private var targetAnnounced = false

    fun next(sessionId: String?, count: Int, qualityIssue: String?, assessment: CurlFormResult?,
             elapsedMs: Long, assessmentAtElapsedMs: Long, nowElapsedRealtimeMs: Long): CurlVoiceCue? {
        if (sessionId.isNullOrBlank()) return null
        if (boundSession == null) boundSession = sessionId
        if (boundSession != sessionId) return null
        if (count >= 8 && !targetAnnounced && qualityIssue == null) {
            targetAnnounced = true
            lastCycle = assessment?.cycleId
            return CurlVoiceCue(CurlVoiceCueKind.TARGET_REACHED, null,
                "Eight reached. Finish lowering, hold your arm down, then tap Finish.")
        }
        if (assessment == null || assessment.cycleId <= 0 || assessment.cycleId > count ||
            (lastCycle != null && assessment.cycleId <= lastCycle!!)) return null
        lastCycle = assessment.cycleId
        val correction = assessment.correction ?: return null
        if (count >= 8 || qualityIssue != null || elapsedMs - assessmentAtElapsedMs !in 0..6000 ||
            (correction == lastCorrection && nowElapsedRealtimeMs - lastCorrectionAt < 8000)) return null
        lastCorrection = correction
        lastCorrectionAt = nowElapsedRealtimeMs
        return CurlVoiceCue(CurlVoiceCueKind.FORM_CORRECTION, assessment.cycleId, correction)
    }
}
