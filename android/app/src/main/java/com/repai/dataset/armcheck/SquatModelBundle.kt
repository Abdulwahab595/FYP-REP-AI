package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import java.security.MessageDigest

data class SquatModelInfo(val id: String, val assetSha256: String, val sourceModelSha256: String,
    val mode: String = "phone_validation_preview", val trainingPeople: Int = 1,
    val trainingWindows: Int = 91, val generalizationValidated: Boolean = false)

class SquatModelBundle private constructor(val info: SquatModelInfo, val parameters: SquatDepthParameters) {
    companion object {
        const val ASSET = "squat_depth_preview_v1.json"
        const val EXPECTED_SHA256 = "f93e049c908f5251e480c218743151e72be9bb3515c3a9af48b781fd5d0cb308"
        fun parse(bytes: ByteArray): SquatModelBundle {
            val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            require(hash==EXPECTED_SHA256) { "Unexpected squat model bundle" }
            val root = JsonParser.parseString(bytes.toString(Charsets.UTF_8)).asJsonObject
            require(root["schema"].asString=="squat-depth-phone-bundle-v1")
            require(root["mode"].asString=="phone_validation_preview")
            require(root["feature"].asString==SquatCoachSettings.FEATURE)
            require(!root["new_person_validated"].asBoolean)
            val p = root.getAsJsonObject("parameters")
            return SquatModelBundle(SquatModelInfo(root["id"].asString, hash, root["source_model_sha256"].asString),
                SquatDepthParameters(p["mean"].asDouble,p["scale"].asDouble,
                    p["coefficient"].asDouble,p["intercept"].asDouble,root["score_margin"].asDouble))
        }
    }
}
