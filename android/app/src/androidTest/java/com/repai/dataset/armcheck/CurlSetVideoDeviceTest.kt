package com.repai.dataset.armcheck

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import com.google.mediapipe.framework.image.BitmapImageBuilder
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Exercises the phone's real encoder, muxer, decoder, dimensions and sample times. */
@RunWith(AndroidJUnit4::class)
class CurlSetVideoDeviceTest {
    @Test fun encodedFramesKeepTheirOriginalTimesAndColours() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "video-codec-check").apply { mkdirs() }
        val session = "encoder-check-" + System.nanoTime()
        val writer = CurlSetVideo(directory, session)
        try {
            repeat(12) { frame ->
                val bitmap = Bitmap.createBitmap(160, 240, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(if (frame < 6) Color.RED else Color.BLUE)
                val input = BitmapImageBuilder(bitmap).build()
                try {
                    assertFalse(bitmap.isRecycled)
                    writer.append(bitmap, 1000L + frame * 100)
                    assertFalse(bitmap.isRecycled)
                } finally {
                    input.close()
                }
                assertTrue(bitmap.isRecycled)
                assertNull(writer.issue)
            }
            val result = checkNotNull(writer.finish())
            assertNull(writer.issue)
            assertEquals(12, result.frameCount)
            assertEquals(1000L, result.startModelTimestampMs)
            assertEquals(2100L, result.lastModelTimestampMs)
            val file = File(directory, result.fileName)
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(file.absolutePath)
                assertEquals(1, extractor.trackCount)
                extractor.selectTrack(0)
                val times = mutableListOf<Long>()
                while (extractor.sampleTime >= 0) {
                    times += extractor.sampleTime
                    if (!extractor.advance()) break
                }
                assertEquals((0..11).map { it * 100_000L }, times)
            } finally {
                extractor.release()
            }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                assertEquals("160", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH))
                assertEquals("240", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
                val red = checkNotNull(retriever.getFrameAtTime(200_000, MediaMetadataRetriever.OPTION_CLOSEST))
                val blue = checkNotNull(retriever.getFrameAtTime(900_000, MediaMetadataRetriever.OPTION_CLOSEST))
                try {
                    assertTrue(Color.red(red.getPixel(80, 120)) > 220)
                    assertTrue(Color.blue(blue.getPixel(80, 120)) > 220)
                } finally {
                    red.recycle()
                    blue.recycle()
                }
            } finally {
                retriever.release()
            }
        } finally {
            File(directory, "$session.mp4").delete()
            File(directory, "$session.video.pending").delete()
        }
    }
}
