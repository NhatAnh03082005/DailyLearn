package com.example.dailylearn

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.data.LearningEventRepository
import com.example.dailylearn.core.data.local.DailyLearnDatabase
import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.flashcard.Flashcard
import com.example.dailylearn.feature.flashcard.FlashcardDeck
import com.example.dailylearn.feature.flashcard.ReviewProgress
import com.example.dailylearn.feature.flashcard.ReviewRating
import com.example.dailylearn.feature.flashcard.data.FlashcardRepository
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewPersistenceTest {
    @Test
    fun reviewAndOneLearningEventSurviveReopeningTheDatabase() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "review-test-${UUID.randomUUID()}.db"
        val deck = FlashcardDeck("owner", "math", "derivatives", "Đạo hàm")
        val card = Flashcard("power-rule", "Derivative of x²?", "2x")
        val session = StudySession(deck.userId, "Owner", deck.workspaceId, "Toán")
        val reviewedAtMillis = 1_700_000_000_000L
        val eventId = "test-review-1"

        var database = Room.databaseBuilder(context, DailyLearnDatabase::class.java, databaseName).build()
        try {
            val repository = FlashcardRepository(database)
            repository.initializeDeck(deck, listOf(card))
            repository.recordReview(deck, card.cardId, eventId, ReviewRating.GOOD, reviewedAtMillis)
            repository.recordReview(deck, card.cardId, eventId, ReviewRating.EASY, reviewedAtMillis + 1)

            val missingCardReview = runCatching {
                repository.recordReview(deck, "missing-card", "uncommitted", ReviewRating.HARD, reviewedAtMillis)
            }
            assertTrue(missingCardReview.isFailure)

            database.close()
            database = Room.databaseBuilder(context, DailyLearnDatabase::class.java, databaseName).build()
            val reopened = FlashcardRepository(database)
            val events = LearningEventRepository(database.learningEventDao())

            assertEquals(
                mapOf(card.cardId to ReviewProgress(ReviewRating.GOOD, reviewedAtMillis, reviewedAtMillis + 259_200_000L)),
                reopened.observeReviewProgress(deck).first(),
            )
            assertEquals(
                listOf(LearningEvent(eventId, "math", "F13", "2023-11-14T22:13:20.000Z", "Đạo hàm")),
                events.observeEvents(session).first(),
            )
            assertTrue(reopened.observeReviewProgress(deck.copy(userId = "different-user")).first().isEmpty())
            assertTrue(events.observeEvents(session.copy(userId = "different-user")).first().isEmpty())
            assertTrue(events.observeEvents(session.copy(workspaceId = "different-workspace")).first().isEmpty())
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }
}
