package com.example.dailylearn.feature.groupchat.domain

import com.example.dailylearn.core.data.ErrorCode
import kotlinx.coroutines.flow.Flow

internal data class PendingChatFile(val id: String, val name: String, val error: ErrorCode?)

internal interface ChatFileRepository {
    fun observePending(roomId: String): Flow<List<PendingChatFile>>
    suspend fun send(roomId: String, contentUri: String)
    suspend fun retry(roomId: String, messageId: String)
    suspend fun discardPending(roomId: String, messageId: String)
    suspend fun importPdf(roomId: String, message: ChatMessage): Boolean
    suspend fun prepareOpen(roomId: String, message: ChatMessage): String
    suspend fun availableDecks(): List<ShareableDeck>
    suspend fun previewDeck(id: String): ChatDeck
    suspend fun sendDeck(roomId: String, deck: ChatDeck)
    suspend fun importDeck(roomId: String, message: ChatMessage): Boolean
}
