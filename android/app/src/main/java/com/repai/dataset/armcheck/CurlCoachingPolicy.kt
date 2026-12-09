package com.repai.dataset.armcheck

enum class CurlCoachingMode { RULES_WITH_MODEL_LOGGING, MODEL_RULE_AGREEMENT }

/** Frozen prototype policy. Models can veto rules; disagreement never means clear. */
object CurlCoachingPolicy {
    const val ID = "per-issue-model-rule-agreement-v1"
    const val RUNTIME_MODE = "experimental_model_rule_agreement"

    fun assess(sessionId: String, side: ActiveArm, returned: CurlReturnAssessment,
               rules: CurlFormResult, learned: CurlLearnedRepResult?, model: CurlLearnedModelInfo?,
               viewConfirmed: Boolean): CurlFormResult {
        fun unknown(reason: String): CurlFormResult {
            val result = CurlIssueResult(CurlIssueState.UNKNOWN, reason)
            return CurlFormResult(returned.cycleId, rules.profile, result, result)
        }
        if (!viewConfirmed) return unknown("side_view_not_confirmed")
        if (returned.status != ReturnAssessmentStatus.RESOLVED) return unknown("return_unresolved")
        if (learned == null || model == null) return unknown("trained_model_unavailable")
        if (sessionId.isBlank() || learned.sessionId != sessionId || learned.activeArm != side.wireName ||
            learned.cycleId != returned.cycleId || rules.cycleId != returned.cycleId ||
            learned.modelId != model.id || model.assetSha256 != CurlLearnedModels.EXPECTED_ASSET_SHA256)
            return unknown("assessment_identity_mismatch")

        fun combine(rule: CurlIssueResult, predicted: CurlLearnedIssueResult, issue: CurlLearnedIssue): CurlIssueResult {
            fun uncertain(reason: String) = CurlIssueResult(CurlIssueState.UNKNOWN, reason)
            val input = predicted.input
            if (input.activeArm != side.wireName || input.cycleId != returned.cycleId || input.issue != issue)
                return uncertain("issue_identity_mismatch")
            if (rule.state == CurlIssueState.UNKNOWN) return uncertain("rule_uncertain:" + rule.reason)
            if (predicted.decision == CurlLearnedDecision.UNASSESSED || !input.qualityScreenPasses ||
                predicted.reasons.isNotEmpty() || input.reasons.isNotEmpty())
                return uncertain("learned_uncertain")
            val feature = input.feature
            val logit = predicted.logit
            if (feature == null || !feature.isFinite() || logit == null || !logit.isFinite())
                return uncertain("invalid_learned_evidence")
            val positive = logit > 0.0
            if ((predicted.decision == CurlLearnedDecision.POSITIVE) != positive ||
                predicted.forcedPositiveForAudit != positive) return uncertain("inconsistent_learned_decision")
            return when {
                rule.state == CurlIssueState.PRESENT && positive ->
                    CurlIssueResult(CurlIssueState.PRESENT, "rule_and_model_agree_issue")
                rule.state == CurlIssueState.NOT_OBSERVED && !positive ->
                    CurlIssueResult(CurlIssueState.NOT_OBSERVED, "rule_and_model_agree_no_issue")
                else -> uncertain("rule_model_disagreement")
            }
        }
        return CurlFormResult(returned.cycleId, rules.profile,
            combine(rules.incompleteExtension, learned.incompleteExtension, CurlLearnedIssue.INCOMPLETE_EXTENSION),
            combine(rules.elbowMovement, learned.upperArmMovement, CurlLearnedIssue.UPPER_ARM_MOVEMENT))
    }
}
