package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import java.security.MessageDigest

enum class CurlLearnedDecision { POSITIVE, NEGATIVE, UNASSESSED }

data class CurlLearnedModelInfo(
    val id: String, val assetSha256: String, val trainingSourceFingerprint: String,
    val trainingConfigSha256: String, val trainingUniqueReps: Int, val trainingUniqueSessions: Int,
    val mode: String = "experimental_logging_only", val controlsSpokenFeedback: Boolean = false
)

data class CurlLearnedIssueResult(
    val input: CurlLearnedInput, val logit: Double?, val forcedPositiveForAudit: Boolean?,
    val decision: CurlLearnedDecision, val reasons: List<String>
)

data class CurlLearnedRepResult(
    val sessionId: String, val activeArm: String, val cycleId: Int, val modelId: String,
    val incompleteExtension: CurlLearnedIssueResult, val upperArmMovement: CurlLearnedIssueResult,
    val controlsSpokenFeedback: Boolean = false
)

/** Frozen learned parameters run beside the coach for physical-phone validation. */
class CurlLearnedModels private constructor(
    val info: CurlLearnedModelInfo, private val parameters: Map<CurlLearnedIssue,CurlLearnedParameters>
) {
    companion object {
        const val ASSET_NAME = "curl_issue_models_v1.json"
        const val EXPECTED_ASSET_SHA256 = "a7f25ab79bae3f040440043f7145e5b131f18aae21c0ba2fa97be8975435630e"

        fun parse(bytes: ByteArray): CurlLearnedModels {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            require(digest == EXPECTED_ASSET_SHA256) { "Unexpected learned model asset." }
            val root = JsonParser.parseString(bytes.toString(Charsets.UTF_8)).asJsonObject
            require(root["schema"].asString == "curl-issue-model-bundle-v1")
            require(root["mode"].asString == "experimental_logging_only")
            val info = CurlLearnedModelInfo(root["id"].asString,digest,root["training_source_fingerprint"].asString,
                root["config_sha256"].asString,root["training_unique_reps"].asInt,root["training_unique_sessions"].asInt)
            val models = root.getAsJsonObject("models")
            val parameters = CurlLearnedIssue.values().associateWith { issue ->
                val m = models[issue.key].asJsonObject
                require(m["schema_version"].asString == "issue-linear-model-v1" && m["issue"].asString == issue.key)
                require(!m["deployable"].asBoolean && m["config_sha256"].asString == info.trainingConfigSha256)
                require(m["source_fingerprint"].asString == info.trainingSourceFingerprint)
                CurlLearnedParameters(issue,m["mean"].asDouble,m["scale"].asDouble,m["coefficient"].asDouble,m["intercept"].asDouble)
            }
            return CurlLearnedModels(info,parameters)
        }
    }

    fun evaluate(
        sessionId: String, side: ActiveArm, returned: CurlReturnAssessment,
        observations: List<ArmObservation>, viewConfirmed: Boolean, viewCaution: Boolean = false
    ): CurlLearnedRepResult {
        fun issueResult(issue: CurlLearnedIssue): CurlLearnedIssueResult {
            val input = CurlLearnedInputAdapter.extract(observations,side,issue,returned.cycleId,
                returned.observedCycle.startMs,returned.returnTimestampMs,
                returned.status == ReturnAssessmentStatus.RESOLVED,viewCaution)
            val score = parameters.getValue(issue).logit(input.feature)
            val reasons = input.reasons.toMutableList()
            if (!viewConfirmed) reasons += "side_view_not_confirmed"
            if (score == null && reasons.isEmpty()) reasons += "invalid_model_score"
            val forced = score?.let { it > 0.0 }
            val decision = if (reasons.isNotEmpty() || forced == null) CurlLearnedDecision.UNASSESSED
                else if (forced) CurlLearnedDecision.POSITIVE else CurlLearnedDecision.NEGATIVE
            return CurlLearnedIssueResult(input,score,forced,decision,reasons.toList())
        }
        return CurlLearnedRepResult(sessionId,side.wireName,returned.cycleId,info.id,
            issueResult(CurlLearnedIssue.INCOMPLETE_EXTENSION),issueResult(CurlLearnedIssue.UPPER_ARM_MOVEMENT))
    }
}
