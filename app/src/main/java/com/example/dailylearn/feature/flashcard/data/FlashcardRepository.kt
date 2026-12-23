package com.example.dailylearn.feature.flashcard.data

import androidx.room.withTransaction
import com.example.dailylearn.core.data.local.DailyLearnDatabase
import com.example.dailylearn.core.data.local.LearningEventEntity
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.feature.flashcard.Flashcard
import com.example.dailylearn.feature.flashcard.FlashcardDeck
import com.example.dailylearn.feature.flashcard.ReviewProgress
import com.example.dailylearn.feature.flashcard.ReviewRating
import com.example.dailylearn.feature.flashcard.scheduleReview
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class FlashcardRepository(private val database: DailyLearnDatabase) {
    private val dao = database.flashcardDao()
    private val reviewDao = database.reviewProgressDao()

    fun observeCards(deck: FlashcardDeck): Flow<List<Flashcard>> =
        dao.observeCards(deck.userId, deck.workspaceId, deck.deckId).map { cards ->
            cards.map { Flashcard(it.cardId, it.question, it.answer, it.citation) }
        }

    fun observeReviewProgress(deck: FlashcardDeck): Flow<Map<String, ReviewProgress>> =
        reviewDao.observeProgress(deck.userId, deck.workspaceId, deck.deckId).map { rows ->
            rows.associate { row ->
                row.cardId to ReviewProgress(row.rating, row.reviewedAtMillis, row.nextReviewAtMillis)
            }
        }

    suspend fun recordReview(
        deck: FlashcardDeck,
        cardId: String,
        eventId: String,
        rating: ReviewRating,
        reviewedAtMillis: Long,
    ) {
        val progress = scheduleReview(rating, reviewedAtMillis)
        val occurredAt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT)
            .apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(Date(reviewedAtMillis))
        val event = LearningEventEntity(eventId, deck.userId, deck.workspaceId, "F13", occurredAt, deck.title)

        database.withTransaction {
            if (database.learningEventDao().insert(event) != -1L) {
                reviewDao.upsert(
                    ReviewProgressEntity(
                        deck.userId, deck.workspaceId, deck.deckId, cardId,
                        rating, progress.reviewedAtMillis, progress.nextReviewAtMillis,
                    )
                )
            }
        }
    }

    suspend fun initializeDeck(deck: FlashcardDeck, sampleCards: List<Flashcard>) {
        dao.seedDeck(
            FlashcardDeckEntity(deck.userId, deck.workspaceId, deck.deckId, deck.title),
            sampleCards.mapIndexed { position, card -> card.toEntity(deck, position) },
        )
    }

    suspend fun saveCard(
        deck: FlashcardDeck,
        cardId: String?,
        question: String,
        answer: String,
        citation: Citation? = null,
    ): String {
        val trimmedQuestion = question.trim()
        val trimmedAnswer = answer.trim()
        require(trimmedQuestion.isNotEmpty() && trimmedAnswer.isNotEmpty())

        if (cardId == null) {
            val card = Flashcard(UUID.randomUUID().toString(), trimmedQuestion, trimmedAnswer, citation)
            dao.appendCard(card.toEntity(deck, position = 0))
            return card.cardId
        }

        check(
            dao.updateContent(
                deck.userId, deck.workspaceId, deck.deckId, cardId, trimmedQuestion, trimmedAnswer
            ) == 1
        )
        return cardId
    }
}

private fun Flashcard.toEntity(deck: FlashcardDeck, position: Int) = FlashcardEntity(
    userId = deck.userId,
    workspaceId = deck.workspaceId,
    deckId = deck.deckId,
    cardId = cardId,
    question = question,
    answer = answer,
    position = position,
    citation = citation,
)
