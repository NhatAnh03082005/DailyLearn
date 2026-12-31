package com.example.dailylearn.feature.groupchat.domain

/** Public snapshot only: no original IDs, citations, review history or personal notes. */
internal data class ChatCard(val question: String, val answer: String)
internal data class ChatDeck(val title: String, val topic: String, val cards: List<ChatCard>) {
    fun isValid() = title.isNotBlank() && topic.isNotBlank() && cards.isNotEmpty() &&
        cards.all { it.question.isNotBlank() && it.answer.isNotBlank() }
}
internal data class ShareableDeck(val id: String, val title: String)

/** Adapter supplied at the composition root, pending the shared C4/P03 contract. */
internal interface ChatDeckAccess {
    suspend fun list(): List<ShareableDeck>
    suspend fun read(id: String): ChatDeck
    suspend fun import(importId: String, deck: ChatDeck): Boolean
}
