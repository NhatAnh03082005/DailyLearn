package com.example.dailylearn.feature.flashcard.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import com.example.dailylearn.core.model.Citation

@Entity(tableName = "flashcard_decks", primaryKeys = ["userId", "workspaceId", "deckId"])
internal data class FlashcardDeckEntity(
    val userId: String,
    val workspaceId: String,
    val deckId: String,
    val title: String,
)

@Entity(
    tableName = "flashcards",
    primaryKeys = ["userId", "workspaceId", "deckId", "cardId"],
    foreignKeys = [
        ForeignKey(
            entity = FlashcardDeckEntity::class,
            parentColumns = ["userId", "workspaceId", "deckId"],
            childColumns = ["userId", "workspaceId", "deckId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
)
internal data class FlashcardEntity(
    val userId: String,
    val workspaceId: String,
    val deckId: String,
    val cardId: String,
    val question: String,
    val answer: String,
    val position: Int,
    @Embedded(prefix = "citation_") val citation: Citation?,
)
