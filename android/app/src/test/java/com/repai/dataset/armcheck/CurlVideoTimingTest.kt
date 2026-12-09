package com.repai.dataset.armcheck

import org.junit.Assert.*
import org.junit.Test

class CurlVideoTimingTest {
    @Test fun cameraTimeMapsExactlyToTheRecordedVideoOrigin() {
        val info = CurlVideoInfo("set.mp4", 1_234_567_890L, 1_234_568_890L, 480, 640, 13)
        assertEquals(0L, info.positionMs(1_234_567_890L))
        assertEquals(83L, info.positionMs(1_234_567_973L))
        assertEquals(1000L, info.positionMs(1_234_568_890L))
        assertNull(info.positionMs(1_234_567_889L))
        assertNull(info.positionMs(1_234_568_891L))
    }

    @Test fun videoByteRangesSupportFullFilesAndPlayerSeeks() {
        assertEquals(CurlVideoRange(0, 999), CurlVideoRange.parse(null, 1000))
        assertEquals(CurlVideoRange(0, 99), CurlVideoRange.parse("bytes=0-99", 1000))
        assertEquals(CurlVideoRange(500, 999), CurlVideoRange.parse("bytes=500-", 1000))
        assertEquals(CurlVideoRange(900, 999), CurlVideoRange.parse("bytes=-100", 1000))
        assertEquals(CurlVideoRange(0, 999), CurlVideoRange.parse("bytes=-2000", 1000))
        assertEquals(CurlVideoRange(700, 999), CurlVideoRange.parse("bytes=700-2000", 1000))
        assertEquals(100L, checkNotNull(CurlVideoRange.parse("bytes=900-", 1000)).length)
        for (header in listOf("bytes=1000-", "bytes=200-100", "bytes=-0", "bytes=-", "bytes=a-b",
                "bytes=0-1,4-6", "bytes=99999999999999999999999999999999-")) {
            assertNull(header, CurlVideoRange.parse(header, 1000))
        }
        assertNull(CurlVideoRange.parse(null, 0))
    }

    @Test fun videoColourConversionMatchesBlackWhiteAndPrimaryColours() {
        fun channels(r: Int, g: Int, b: Int) = listOf(
            CurlVideoPixels.y(r, g, b), CurlVideoPixels.u(r, g, b), CurlVideoPixels.v(r, g, b)
        ).map { it.toInt() and 255 }
        assertEquals(listOf(16, 128, 128), channels(0, 0, 0))
        assertEquals(listOf(235, 128, 128), channels(255, 255, 255))
        assertEquals(listOf(82, 90, 240), channels(255, 0, 0))
        assertEquals(listOf(144, 54, 34), channels(0, 255, 0))
        assertEquals(listOf(41, 240, 110), channels(0, 0, 255))
    }
}
