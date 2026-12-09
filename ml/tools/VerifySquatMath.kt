package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import java.io.File
import kotlin.math.abs

/** Checks the actual native-source scorer against the frozen Python export. */
object VerifySquatMath {
    @JvmStatic fun main(args: Array<String>) {
        val fixture = JsonParser.parseString(File(args[0]).readText()).asJsonObject
        val values = fixture.getAsJsonObject("parameters")
        val model = SquatDepthParameters(values["mean"].asDouble, values["scale"].asDouble,
            values["coefficient"].asDouble, values["intercept"].asDouble, fixture["margin"].asDouble)
        var count = 0
        for (element in fixture.getAsJsonArray("cases")) {
            val row = element.asJsonObject
            val value = row["feature"].let { if (it.isJsonNull) null else it.asDouble }
            val result = SquatDepthMath.assess(value, row["eligible"].asBoolean, model)
            check(result.state.name == row["expected_state"].asString) { "Native decision differs at case $count" }
            if (!row["score"].isJsonNull) check(abs(checkNotNull(result.uncalibratedScore)-row["score"].asDouble)<1e-12)
            if (row.has("angles")) {
                val angles = row.getAsJsonArray("angles").map { it.asDouble }
                val percentile = SquatDepthMath.percentile10(angles)
                check(abs(checkNotNull(percentile)-checkNotNull(value))<1e-10)
            }
            count++
        }
        println("Native squat math: $count Python/Kotlin score, policy and percentile cases passed.")
    }
}
