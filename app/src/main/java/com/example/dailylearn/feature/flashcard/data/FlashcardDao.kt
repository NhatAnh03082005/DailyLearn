package com.example.dailylearn.feature.flashcard.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class FlashcardDao {
    @Query(
        """
        SELECT * FROM flashcards
        WHERE userId = :userId AND workspaceId = :workspaceId AND deckId = :deckId
        ORDER BY position, cardId
        """
    )
    abstract fun observeCards(
        userId: String,
        workspaceId: String,
        deckId: String,
    ): Flow<List<FlashcardEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertDeck(deck: FlashcardDeckEntity): Long

    @Insert
    protected abstract suspend fun insertCards(cards: List<FlashcardEntity>)

    @Insert
    protected abstract suspend fun insertCard(card: FlashcardEntity)

    @Query(
        """
        SELECT COALESCE(MAX(position), -1) + 1 FROM flashcards
        WHERE userId = :userId AND workspaceId = :workspaceId AND deckId = :deckId
        """
    )
    protected abstract suspend fun nextPosition(userId: String, workspaceId: String, deckId: String): Int

    @Query(
        """
        UPDATE flashcards SET question = :question, answer = :answer
        WHERE userId = :userId AND workspaceId = :workspaceId AND deckId = :deckId AND cardId = :cardId
        """
    )
    abstract suspend fun updateContent(
        userId: String,
        workspaceId: String,
        deckId: String,
        cardId: String,
        question: String,
        answer: String,
    ): Int

    @Transaction
    open suspend fun seedDeck(deck: FlashcardDeckEntity, cards: List<FlashcardEntity>) {
        if (insertDeck(deck) != -1L) {
            insertCards(cards)
        }
    }

    @Transaction
    open suspend fun appendCard(card: FlashcardEntity) {
        val position = nextPosition(card.userId, card.workspaceId, card.deckId)
        insertCard(card.copy(position = position))
    }
}
