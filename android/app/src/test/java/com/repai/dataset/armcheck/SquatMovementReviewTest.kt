package com.repai.dataset.armcheck

import org.junit.Assert.*
import org.junit.Test

class SquatMovementReviewTest {
    private fun record()=checkNotNull(javaClass.getResourceAsStream("/squat_review_phone_v17.json"))
        .bufferedReader().use { SquatCoachJson.decode(it.readText()) }

    @Test fun realSavedReviewExcludesSetupAndRetainsUnknownResults() {
        val r=record();assertEquals(5,r.referenceAttempts!!.size)
        val review=SquatMovementReview.from(r)!!
        assertEquals("squat_depth",review.exercise);assertEquals("right",review.arm)
        assertEquals(8,review.count);assertEquals(8,review.reps.size);assertEquals(1,review.initialRep)
        assertEquals(listOf(CurlIssueState.PRESENT,CurlIssueState.UNKNOWN,CurlIssueState.PRESENT,
            CurlIssueState.NOT_OBSERVED,CurlIssueState.PRESENT,CurlIssueState.UNKNOWN,
            CurlIssueState.UNKNOWN,CurlIssueState.UNKNOWN),review.reps.map { it.straightening })
        assertTrue(review.reps.all { it.clip!!.videoStartMs!=null })
        assertTrue(review.reps.all { it.clip!!.frames.all { f -> setOf(24,26,28).all { id -> f.points.any { it.index==id } } } })
        val video=checkNotNull(r.video)
        assertEquals(video.fileName,review.videoFileName)
        assertEquals(r.reps.first().motion.startMs-video.startModelTimestampMs,review.reps.first().clip!!.videoStartMs)
        assertEquals(r.reps.first().motion.flexionPeakMs-r.reps.first().motion.startMs,review.reps.first().clip!!.phasePeakMs)
    }
    @Test fun missingVideoRetainsPoseAndMissingFramesDoNotInventReplay() {
        val r=record()
        val pose=SquatMovementReview.from(r.copy(video=null))!!
        assertNull(pose.videoFileName);assertTrue(pose.reps.all { it.clip!!.videoStartMs==null })
        assertNull(SquatMovementReview.from(r.copy(frames=emptyList())))
        assertNull(SquatMovementReview.from(r.copy(reps=emptyList(),detectedReps=0)))
    }
}
