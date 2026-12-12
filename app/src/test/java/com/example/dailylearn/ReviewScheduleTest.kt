package com.example.dailylearn

import com.example.dailylearn.feature.flashcard.ReviewRating
import com.example.dailylearn.feature.flashcard.scheduleReview
import org.junit.Assert.assertEquals
import org.junit.Test

class ReviewScheduleTest {
    @Test
    fun seminarRatingsUseTheAgreedIntervals() {
        val reviewedAtMillis = 1_700_000_000_000L
        val millisecondsPerDay = 86_400_000L
        val expectedDelays = mapOf(
            ReviewRating.AGAIN to 600_000L,
            ReviewRating.HARD to millisecondsPerDay,
            ReviewRating.GOOD to 3 * millisecondsPerDay,
            ReviewRating.EASY to 7 * millisecondsPerDay,
        )

        for ((rating, delayMillis) in expectedDelays) {
            val progress = scheduleReview(rating, reviewedAtMillis)
            assertEquals(rating, progress.rating)
            assertEquals(reviewedAtMillis, progress.reviewedAtMillis)
            assertEquals(reviewedAtMillis + delayMillis, progress.nextReviewAtMillis)
        }
    }
}
