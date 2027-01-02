package com.example.dailylearn.feature.flashcard.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckMergeTest {
    private val one = StudyCard("1", "q1", "a1", streak = 1, dueAtMillis = 100)
    private val two = StudyCard("2", "q2", "a2")
    private val base = Deck("deck", "Title", "Topic", listOf(one, two))

    @Test fun unitesIndependentChanges() {
        val local = base.copy(title = "Renamed", cards = listOf(one.copy(question = "edited"), two, StudyCard("3", "q3", "a3")))
        val remote = base.copy(topic = "New topic", cards = listOf(one.copy(streak = 2, dueAtMillis = 900), StudyCard("4", "q4", "a4")))
        val result = mergeDecks(base, local, remote)
        assertTrue(result.conflicts.isEmpty())
        assertEquals("Renamed" to "New topic", result.deck.title to result.deck.topic)
        assertEquals(listOf("1", "3", "4"), result.deck.cards.map { it.id })
        assertEquals(StudyCard("1", "edited", "a1", streak = 2, dueAtMillis = 900), result.deck.cards.first())
    }

    @Test fun keepsBothVersionsOfACardEditedTwice() {
        val local = base.copy(cards = listOf(one.copy(answer = "mine"), two))
        val remote = base.copy(cards = listOf(one.copy(answer = "theirs"), two))
        val result = mergeDecks(base, local, remote)
        assertEquals(listOf("mine", "theirs", "a2"), result.deck.cards.map { it.answer })
        assertEquals(3, result.deck.cards.distinctBy { it.id }.size)
        val conflict = result.conflicts.single()
        assertEquals("mine" to "theirs", conflict.local.answer to conflict.remote.answer)
        assertEquals(result, mergeDecks(base, local, remote))
    }

    @Test fun anEditedCardSurvivesDeletionOnTheOtherDevice() {
        val edited = one.copy(question = "edited")
        val kept = mergeDecks(base, base.copy(cards = listOf(edited)), base.copy(cards = listOf(two.copy(answer = "new"))))
        assertEquals(listOf("edited", "q2"), kept.deck.cards.map { it.question })
        val removed = mergeDecks(base, base.copy(title = "x"), base.copy(cards = listOf(two)))
        assertEquals(listOf("2"), removed.deck.cards.map { it.id })
    }

    @Test fun reviewsOnBothDevicesUseTheEarlierDate() {
        val local = base.copy(cards = listOf(one.copy(streak = 2, dueAtMillis = 500), two))
        val remote = base.copy(cards = listOf(one.copy(streak = 0, dueAtMillis = 200), two))
        assertEquals(one.copy(streak = 0, dueAtMillis = 200), mergeDecks(base, local, remote).deck.cards.first())
    }

    @Test fun identicalSamplesDoNotConflict() {
        val result = mergeDecks(null, base, base)
        assertEquals(base, result.deck)
        assertTrue(result.conflicts.isEmpty())
    }

    @Test fun reviewDropsCardsThatNoLongerExist() {
        val review = Review("s", listOf("1", "2"), setOf("1"))
        assertEquals(Review("s", listOf("2")), review.keepOnly(listOf(two)))
        assertNull(review.keepOnly(emptyList()))
    }
}
