package com.example.dailylearn.feature.flashcard

import com.example.dailylearn.core.model.Citation

internal data class FlashcardDeck(
    val userId: String,
    val workspaceId: String,
    val deckId: String,
    val title: String,
)

internal data class Flashcard(
    val cardId: String,
    val question: String,
    val answer: String,
    val citation: Citation? = null,
)
