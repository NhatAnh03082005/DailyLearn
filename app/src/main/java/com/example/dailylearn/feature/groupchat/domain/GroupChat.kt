package com.example.dailylearn.feature.groupchat.domain

import com.example.dailylearn.core.data.ErrorCode
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** The room transaction assigns a unique, increasing sequence to every message. */
internal data class MessagePosition(val sequence: Long, val messageId: String) : Comparable<MessagePosition> {
    override fun compareTo(other: MessagePosition): Int = sequence.compareTo(other.sequence)
}

internal data class Conversation(val id: String, val title: String, val members: List<String>)
internal data class ConversationListing(val rooms: List<Conversation>, val offline: Boolean)
internal data class ChatMessage(val id: String, val senderId: String, val text: String, val position: MessagePosition,
    val file: ChatFile? = null, val deck: ChatDeck? = null)
internal data class PendingMessage(val id: String, val roomId: String, val text: String, val error: ErrorCode?)
internal data class ChatSnapshot(val messages: List<ChatMessage>, val cursor: MessagePosition?, val offline: Boolean = false) {
    fun unreadFor(userId: String): Int = messages.count { it.senderId != userId && (cursor == null || it.position > cursor) }
}

internal object ChatValidation {
    fun validId(value: String): Boolean = value.isNotBlank() && value.length <= 128 &&
        value.none { it == '/' || it.isISOControl() }

    fun members(userId: String, others: List<String>): List<String>? {
        val members = (listOf(userId) + others).map(String::trim).distinct()
        return members.takeIf { it.size >= 2 && it.all(::validId) && userId in it }
    }

    fun message(text: String): String? = text.trim().takeIf { it.isNotEmpty() }
}

internal interface GroupChatRepository {
    val userId: String
    val workspaceId: String
    fun observeConversations(): Flow<ConversationListing>
    fun observeConversation(id: String): Flow<Conversation>
    fun observeSnapshot(id: String): Flow<ChatSnapshot>
    fun observeOutbox(id: String): Flow<List<PendingMessage>>
    suspend fun createConversation(title: String, members: List<String>, requestId: String = UUID.randomUUID().toString()): String
    suspend fun enqueue(roomId: String, text: String)
    suspend fun retry(roomId: String, messageId: String)
    suspend fun retryPending()
    suspend fun markRead(roomId: String, position: MessagePosition)
}
