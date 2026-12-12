package com.example.dailylearn.feature.flashcard

import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

internal enum class ReviewRating(val interval: Duration) {
    AGAIN(10.minutes),
    HARD(1.days),
    GOOD(3.days),
    EASY(7.days),
}

internal data class ReviewProgress(
    val rating: ReviewRating,
    val reviewedAtMillis: Long,
    val nextReviewAtMillis: Long,
)

internal fun scheduleReview(rating: ReviewRating, reviewedAtMillis: Long) = ReviewProgress(
    rating = rating,
    reviewedAtMillis = reviewedAtMillis,
    nextReviewAtMillis = reviewedAtMillis + rating.interval.inWholeMilliseconds,
)
