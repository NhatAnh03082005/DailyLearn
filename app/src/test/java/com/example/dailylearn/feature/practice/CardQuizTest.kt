package com.example.dailylearn.feature.practice

import com.example.dailylearn.feature.practice.domain.QuizCard
import com.example.dailylearn.feature.practice.domain.cardQuiz
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardQuizTest {
    private val cards = List(12) { QuizCard("$it", "Q$it", "Value ${it % 4}") }

    @Test fun onlyFirstTenCardsSupplyOptionsAndSources() {
        val exam = requireNotNull(cardQuiz("deck", "Title", cards))
        assertEquals("deck", exam.deckId)
        assertEquals(cards.take(10).map { it.id }, exam.questions.map { it.cardId })
        exam.questions.forEachIndexed { index, item ->
            assertEquals(4, item.options.map { it.text }.distinct().size)
            assertEquals(cards[index].answer, item.options.single { it.id == item.correctOptionId }.text)
        }
    }

    @Test fun normalizedDuplicatesDoNotCountAndLaterCardsCannotRescueBatch() {
        val input = cards.mapIndexed { i, c ->
            if (i == 3 || i == 7) c.copy(answer = "  vaLUE\t  1 ") else c
        }
        assertNull(cardQuiz("deck", "Title", input))
        assertNull(cardQuiz("deck", "Title", cards.take(9)))
    }
}
