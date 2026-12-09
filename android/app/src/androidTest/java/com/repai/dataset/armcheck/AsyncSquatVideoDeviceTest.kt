package com.repai.dataset.armcheck

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaExtractor
import android.media.MediaMetadataRetriever
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.mediapipe.framework.image.BitmapImageBuilder
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Must run on a phone: copied input must survive MPImage.close on the pose worker. */
@RunWith(AndroidJUnit4::class)
class AsyncSquatVideoDeviceTest {
    @Test fun copiedFramesSurviveImmediatePoseImageCloseAndKeepSourceTimes() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val directory=File(context.cacheDir,"squat-video-copy-check").apply { mkdirs() }
        val id="copy-check-${System.nanoTime()}"
        val writer=AsyncSquatVideo(directory,id)
        try {
            repeat(10) { index ->
                val bitmap=Bitmap.createBitmap(160,240,Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.GREEN)
                val input=BitmapImageBuilder(bitmap).build()
                try { writer.offer(bitmap,1000+index*375L) }
                finally { input.close() }
                assertTrue(bitmap.isRecycled)
                Thread.sleep(375)
            }
            val result=writer.finish()
            assertNull(result.issue)
            val video=checkNotNull(result.info)
            assertTrue(video.frameCount>=2)
            assertSame(result,writer.finish())
            val file=File(directory,video.fileName)
            val extractor=MediaExtractor()
            try {
                extractor.setDataSource(file.absolutePath);extractor.selectTrack(0)
                val times=mutableListOf<Long>()
                while(extractor.sampleTime>=0) {
                    times+=extractor.sampleTime
                    if(!extractor.advance()) break
                }
                assertEquals(video.frameCount,times.size)
                assertEquals(0L,times.first())
                assertTrue(times.zipWithNext().all { (a,b) -> b>a })
                assertTrue(times.all { it%375_000L==0L })
                assertEquals((video.lastModelTimestampMs-video.startModelTimestampMs)*1000,times.last())
            } finally { extractor.release() }
            val retriever=MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                val image=checkNotNull(retriever.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST))
                try { assertTrue(Color.green(image.getPixel(80,120))>220) }
                finally { image.recycle() }
            } finally { retriever.release() }
        } finally {
            writer.finish()
            File(directory,"$id.mp4").delete()
            File(directory,"$id.video.pending").delete()
        }
    }
}
