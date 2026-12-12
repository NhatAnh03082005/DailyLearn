package com.example.dailylearn

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.data.local.DailyLearnDatabase
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.feature.flashcard.Flashcard
import com.example.dailylearn.feature.flashcard.FlashcardDeck
import com.example.dailylearn.feature.flashcard.data.FlashcardRepository
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlashcardPersistenceTest {
    @Test
    fun cardsKeepEditsWhenDatabaseReopensAndSeedRunsAgain() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "flashcard-test-${UUID.randomUUID()}.db"
        val deck = FlashcardDeck("owner", "math", "derivatives", "Derivatives")
        val citation = Citation("pdf", 1, 2, "power-rule", "Power rule")
        val seedCard = Flashcard("seed-card", "Derivative of x²?", "2x", citation)
        val seedCards = listOf(seedCard)
        var database = Room.databaseBuilder(context, DailyLearnDatabase::class.java, databaseName).build()

        try {
            val repository = FlashcardRepository(database.flashcardDao())
            repository.initializeDeck(deck, seedCards)
            repository.saveCard(deck, seedCard.cardId, seedCard.question, "  2 times x  ")
            repository.saveCard(deck, null, "  Derivative of a constant?  ", "  Zero  ")
            val addedCardId = repository.observeCards(deck).first().last().cardId

            database.close()
            database = Room.databaseBuilder(context, DailyLearnDatabase::class.java, databaseName).build()
            val reopened = FlashcardRepository(database.flashcardDao())
            reopened.initializeDeck(deck, seedCards)
            val cards = reopened.observeCards(deck).first()

            assertEquals(2, cards.size)
            assertEquals(seedCard.copy(answer = "2 times x"), cards.first())
            assertEquals(addedCardId, cards.last().cardId)
            assertEquals("Derivative of a constant?", cards.last().question)
            assertEquals("Zero", cards.last().answer)
            assertNull(cards.last().citation)
            assertTrue(reopened.observeCards(deck.copy(userId = "other-owner")).first().isEmpty())
            assertTrue(reopened.observeCards(deck.copy(workspaceId = "other-workspace")).first().isEmpty())
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }
}
