package com.example.dailylearn.feature.flashcard.data

import com.example.dailylearn.feature.flashcard.Flashcard
import com.example.dailylearn.feature.flashcard.FlashcardDeck
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class FlashcardRepository(private val dao: FlashcardDao) {
    fun observeCards(deck: FlashcardDeck): Flow<List<Flashcard>> =
        dao.observeCards(deck.userId, deck.workspaceId, deck.deckId).map { cards ->
            cards.map { Flashcard(it.cardId, it.question, it.answer, it.citation) }
        }

    suspend fun initializeDeck(deck: FlashcardDeck, sampleCards: List<Flashcard>) {
        dao.seedDeck(
            FlashcardDeckEntity(deck.userId, deck.workspaceId, deck.deckId, deck.title),
            sampleCards.mapIndexed { position, card -> card.toEntity(deck, position) },
        )
    }

    suspend fun saveCard(deck: FlashcardDeck, cardId: String?, question: String, answer: String) {
        val trimmedQuestion = question.trim()
        val trimmedAnswer = answer.trim()
        require(trimmedQuestion.isNotEmpty() && trimmedAnswer.isNotEmpty())

        if (cardId == null) {
            val card = Flashcard(UUID.randomUUID().toString(), trimmedQuestion, trimmedAnswer)
            dao.appendCard(card.toEntity(deck, position = 0))
        } else {
            check(
                dao.updateContent(
                    deck.userId, deck.workspaceId, deck.deckId, cardId, trimmedQuestion, trimmedAnswer
                ) == 1
            )
        }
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
