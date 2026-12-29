package com.example.dailylearn.feature.flashcard.domain

import com.example.dailylearn.core.domain.repository.FlashcardDraftInbox
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.flashcard.ReviewRating
import kotlinx.coroutines.flow.Flow

internal data class StudyCard(
    val id: String,
    val question: String,
    val answer: String,
    val citations: List<Citation> = emptyList(),
    val streak: Int = 0,
    val dueAtMillis: Long? = null,
) {
    /** F-FC02: consecutive recalls extend the base interval. A lapse resets the streak. */
    fun rate(rating: ReviewRating, now: Long): StudyCard {
        val recalled = rating != ReviewRating.AGAIN
        val factor = if (recalled) 1 + streak.coerceAtMost(9) else 1
        return copy(
            streak = if (recalled) streak + 1 else 0,
            dueAtMillis = now + rating.interval.inWholeMilliseconds * factor,
        )
    }
}

internal data class Deck(
    val id: String,
    val title: String,
    val topic: String,
    val cards: List<StudyCard>,
    val review: Review? = null,
) {
    /** F-KT06: preserve the first ten cards in order and require four meaningful alternatives. */
    fun quizCards(): List<StudyCard> {
        val first = cards.take(10)
        val whitespace = Regex("[\\s\\p{Z}]+")
        val choices = first.distinctBy { it.answer.trim().replace(whitespace, " ").lowercase() }
        return if (first.size == 10 && choices.size >= 4) first else emptyList()
    }
}

internal data class Review(
    val sessionId: String,
    val remaining: List<String>,
    val rated: Set<String> = emptySet(),
) {
    /** F-FC02: repeat each lapse once so a difficult card cannot trap the learner. */
    fun advance(rating: ReviewRating): Review {
        val id = remaining.first()
        val repeat = rating == ReviewRating.AGAIN && id !in rated
        return copy(remaining = remaining.drop(1) + listOfNotNull(id.takeIf { repeat }), rated = rated + id)
    }
}

internal fun reviewIds(cards: List<StudyCard>, now: Long): List<String> =
    cards.filter { it.dueAtMillis == null || it.dueAtMillis <= now }
        .sortedBy { it.dueAtMillis ?: Long.MAX_VALUE }.take(5).map { it.id }

internal data class ReviewCompletion(
    val sessionId: String,
    val completedAtMillis: Long,
    val timeZoneId: String,
    val topic: String,
    val ratedCardCount: Int,
)

// C4 stays feature-local pending P03. Only public fields can cross the snapshot boundary.
internal data class SharedCard(val question: String, val answer: String)
internal data class DeckContent(val title: String, val topic: String, val cards: List<SharedCard>)
internal enum class DeckImportSource { COMMUNITY, CHAT }
internal data class DeckImportRequest(
    val importId: String,
    val source: DeckImportSource,
    val title: String,
    val topic: String,
    val cards: List<SharedCard>,
)
internal data class DeckImportResult(val deckId: String, val cardCount: Int, val alreadyImported: Boolean)

internal interface DeckStore : FlashcardDraftInbox {
    suspend fun decks(session: StudySession): List<Deck>
    suspend fun card(session: StudySession, deckId: String, cardId: String): StudyCard? =
        decks(session).find { it.id == deckId }?.cards?.find { it.id == cardId }

    suspend fun saveDeck(session: StudySession, id: String?, title: String, topic: String): String
    suspend fun saveCard(session: StudySession, deckId: String, id: String?, question: String, answer: String)
    suspend fun remove(session: StudySession, deckId: String, cardId: String? = null)
    suspend fun exportPdf(session: StudySession, deckId: String, destination: String, answerLabel: String)
    suspend fun approve(session: StudySession, deckId: String, batchId: String, draftId: String, card: SharedCard)
    suspend fun pendingDrafts(session: StudySession): List<String>
    suspend fun read(session: StudySession, deckId: String): DeckContent
    suspend fun import(session: StudySession, request: DeckImportRequest): DeckImportResult
    suspend fun startReview(session: StudySession, deckId: String)
    suspend fun rate(session: StudySession, deckId: String, expected: Review, rating: ReviewRating)
    fun pendingReviews(session: StudySession): Flow<List<ReviewCompletion>>
    suspend fun markDelivered(session: StudySession, sessionId: String)
}
