package com.repai.dataset.armcheck

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class CurlLearnedMathTest {
    @Test fun pythonFeaturesAndScoresMatchAcrossLegacyAndDevelopmentSequences() {
        val stream = checkNotNull(javaClass.getResourceAsStream("/curl_learned_math_parity.json"))
        val fixture = stream.bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        val models = fixture.getAsJsonObject("models")
        val cases = fixture.getAsJsonArray("cases")
        assertEquals(2062, cases.size())
        for (entry in cases) {
            val row = entry.asJsonObject
            val key = row["issue"].asString
            val issue = CurlLearnedIssue.values().single { it.key == key }
            val json = models[key].asJsonObject
            val model = CurlLearnedParameters(issue, json["mean"].asDouble, json["scale"].asDouble,
                json["coefficient"].asDouble, json["intercept"].asDouble)
            val values = row.getAsJsonArray("values").map { it.asDouble }.toDoubleArray()
            val feature = CurlLearnedMath.feature(values, issue)
            val name = row["name"].asString + "/" + key
            if (row["expected_feature"].isJsonNull) {
                assertNull(name, feature)
                assertNull(name, model.logit(feature))
            } else {
                assertNotNull(name, feature)
                assertEquals(name, row["expected_feature"].asDouble, feature!!, 1e-8)
                val logit = checkNotNull(model.logit(feature))
                assertEquals(name, row["expected_logit"].asDouble, logit, 1e-10)
                assertEquals(name, row["expected_positive"].asBoolean, logit > 0.0)
            }
        }
    }

    @Test fun extensionExcludesStartingPostureAndRequiresReturnEvidence() {
        assertEquals(120.0, CurlLearnedMath.feature(doubleArrayOf(180.0,150.0,90.0,30.0,60.0,90.0,120.0,120.0),
            CurlLearnedIssue.INCOMPLETE_EXTENSION)!!, 1e-12)
        assertNull(CurlLearnedMath.feature(doubleArrayOf(160.0,100.0,60.0,30.0), CurlLearnedIssue.INCOMPLETE_EXTENSION))
    }

    @Test fun tiedMinimumUsesFirstPosition() {
        assertEquals(46.0, CurlLearnedMath.feature(doubleArrayOf(100.0,30.0,30.0,30.0,50.0),
            CurlLearnedIssue.INCOMPLETE_EXTENSION)!!, 1e-12)
    }

    @Test fun constantShoulderOffsetAndOrderDoNotChangeMotionFeature() {
        val values = doubleArrayOf(3.0,4.0,5.0,9.0,13.0,15.0,9.0,6.0)
        val expected = CurlLearnedMath.feature(values, CurlLearnedIssue.UPPER_ARM_MOVEMENT)!!
        assertEquals(expected, CurlLearnedMath.feature(values.map { it + 30 }.toDoubleArray(), CurlLearnedIssue.UPPER_ARM_MOVEMENT)!!, 1e-12)
        assertEquals(expected, CurlLearnedMath.feature(values.reversedArray(), CurlLearnedIssue.UPPER_ARM_MOVEMENT)!!, 1e-12)
    }

    @Test fun invalidFeatureEvidenceIsUnassessed() {
        for (issue in CurlLearnedIssue.values()) {
            for (bad in listOf(Double.NaN, Double.POSITIVE_INFINITY, -1.0, 181.0)) {
                assertNull(CurlLearnedMath.feature(doubleArrayOf(90.0,30.0,60.0,bad), issue))
            }
            assertNull(CurlLearnedMath.feature(doubleArrayOf(90.0,30.0,60.0), issue))
        }
        val model = CurlLearnedParameters(CurlLearnedIssue.UPPER_ARM_MOVEMENT,10.0,2.0,1.0,0.0)
        assertNull(model.logit(null)); assertNull(model.logit(Double.NaN))
        assertNull(model.logit(181.0))
        assertEquals(0.0, model.logit(10.0)!!, 0.0)
        assertFalse(model.logit(10.0)!! > 0.0)
    }

    @Test fun incompatibleModelParametersAreRejected() {
        for (parameters in listOf(doubleArrayOf(0.0,0.0,1.0,0.0),doubleArrayOf(0.0,1.0,-1.0,0.0),
            doubleArrayOf(Double.NaN,1.0,1.0,0.0))) {
            try {
                CurlLearnedParameters(CurlLearnedIssue.UPPER_ARM_MOVEMENT,parameters[0],parameters[1],parameters[2],parameters[3])
                fail("Invalid model accepted")
            } catch (_: IllegalArgumentException) { }
        }
    }
}
