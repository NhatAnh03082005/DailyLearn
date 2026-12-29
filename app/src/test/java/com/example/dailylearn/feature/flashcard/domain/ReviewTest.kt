package com.example.dailylearn.feature.flashcard.domain

import com.example.dailylearn.feature.flashcard.ReviewRating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewTest {
    private val now = 1_000_000L
    private val card = StudyCard("a", "front", "back")

    @Test
    fun quizKeepsFirstTenAndIgnoresLaterAlternatives() {
        val cards = (1..11).map {
            card.copy(id = "$it", answer = when (it) {
                1, 2 -> "A  B"
                3 -> " a\u00a0b "
                4 -> "C"
                11 -> "E"
                else -> "D"
            })
        }
        val deck = Deck("deck", "title", "topic", cards)
        assertTrue(deck.quizCards().isEmpty())
        val valid = cards.take(9) + cards.last() + cards[9]
        assertEquals(valid.take(10), deck.copy(cards = valid).quizCards())
    }

    @Test
    fun dueBeforeNewAndNeverMoreThanFive() {
        val cards = (1..8).map { card.copy(id = "$it") } +
            card.copy(id = "future", dueAtMillis = now + 1) +
            card.copy(id = "due", dueAtMillis = now) +
            card.copy(id = "late", dueAtMillis = now - 1)
        assertEquals(listOf("late", "due", "1", "2", "3"), reviewIds(cards, now))
    }

    @Test
    fun sameRatingUsesHistoryAndLapseResetsIt() {
        val first = card.rate(ReviewRating.GOOD, now)
        val next = first.rate(ReviewRating.GOOD, now)
        assertTrue(requireNotNull(next.dueAtMillis) > requireNotNull(first.dueAtMillis))
        assertEquals(0, next.rate(ReviewRating.AGAIN, now).streak)
    }

    @Test
    fun forgottenCardReturnsExactlyOnce() {
        val session = Review("session", listOf("a", "b"))
        val retry = session.advance(ReviewRating.AGAIN)
        assertEquals(listOf("b", "a"), retry.remaining)
        val end = retry.advance(ReviewRating.GOOD).advance(ReviewRating.AGAIN)
        assertTrue(end.remaining.isEmpty())
        assertEquals(setOf("a", "b"), end.rated)
    }
}
