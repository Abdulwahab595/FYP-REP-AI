package com.repai.dataset.armcheck

import org.junit.Assert.*
import org.junit.Test

class SquatDepthMathTest {
    private val parameters = SquatDepthParameters(120.0, 20.0, 3.0, 0.0)

    @Test fun percentileIsLinearAndDoesNotDependOnInputOrdering() {
        assertEquals(20.0, SquatDepthMath.percentile10(listOf(180.0, 0.0, 100.0))!!, 1e-12)
        assertEquals(83.0, SquatDepthMath.percentile10(listOf(110.0, 90.0, 80.0, 100.0))!!, 1e-12)
        assertNull(SquatDepthMath.percentile10(emptyList()))
        assertNull(SquatDepthMath.percentile10(listOf(Double.NaN)))
    }

    @Test fun scoreMarginAndMeasurementQualityPreserveUnknown() {
        assertEquals(SquatDepthState.REFERENCE_DEPTH, SquatDepthMath.assess(80.0, true, parameters).state)
        assertEquals(SquatDepthState.SHALLOW, SquatDepthMath.assess(160.0, true, parameters).state)
        assertEquals(SquatDepthState.UNKNOWN, SquatDepthMath.assess(120.0, true, parameters).state)
        assertEquals(SquatDepthState.UNKNOWN, SquatDepthMath.assess(160.0, false, parameters).state)
        assertNull(SquatDepthMath.assess(Double.POSITIVE_INFINITY, true, parameters).uncalibratedScore)
    }

    @Test fun InvalidParametersAndAnglesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { SquatDepthParameters(120.0, 0.0, 3.0, 0.0) }
        assertThrows(IllegalArgumentException::class.java) { SquatDepthParameters(120.0, 20.0, -3.0, 0.0) }
        assertThrows(IllegalArgumentException::class.java) { SquatDepthParameters(120.0, 20.0, 3.0, Double.NaN) }
        assertNull(SquatDepthMath.logit(-1.0, parameters))
        assertNull(SquatDepthMath.logit(181.0, parameters))
    }
}
