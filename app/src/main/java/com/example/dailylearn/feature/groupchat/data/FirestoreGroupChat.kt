package com.example.dailylearn.feature.groupchat.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.feature.groupchat.domain.ChatMessage
import com.example.dailylearn.feature.groupchat.domain.ChatFile
import com.example.dailylearn.feature.groupchat.domain.ChatFileType
import com.example.dailylearn.feature.groupchat.domain.ChatDeck
import com.example.dailylearn.feature.groupchat.domain.ChatCard
import com.example.dailylearn.feature.groupchat.domain.ChatSnapshot
import com.example.dailylearn.feature.groupchat.domain.ChatValidation
import com.example.dailylearn.feature.groupchat.domain.Conversation
import com.example.dailylearn.feature.groupchat.domain.ConversationListing
import com.example.dailylearn.feature.groupchat.domain.GroupChatRepository
import com.example.dailylearn.feature.groupchat.domain.MessagePosition
import com.example.dailylearn.feature.groupchat.domain.PendingMessage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** Server-authorized, feature-local chat adapter. A room's member list is immutable in v1. */
internal class FirestoreGroupChat(
    override val userId: String,
    override val workspaceId: String,
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val outbox: ChatOutboxDao,
) : GroupChatRepository {
    private val rooms = firestore.collection("studyConversations")
    private val sendLock = Mutex()
    private data class MessageBatch(val messages: List<ChatMessage>, val offline: Boolean)

    private fun requireSession() {
        if (!ChatValidation.validId(workspaceId)) throw StudyDataException(ErrorCode.INVALID_INPUT)
        val current = auth.currentUser
        if (current == null || current.isAnonymous || current.uid != userId) {
            throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        }
    }

    private suspend fun verifyMembership(roomId: String) {
        requireSession()
        if (!ChatValidation.validId(roomId)) throw StudyDataException(ErrorCode.INVALID_INPUT)
        val ref = rooms.document(roomId)
        val room = try { ref.get(Source.SERVER).await() } catch (failure: Exception) {
            if (failure.toErrorCode() != ErrorCode.OFFLINE) throw failure
            ref.get(Source.CACHE).await()
        }
        requireSession()
        if (!room.exists() || userId !in (room.get("memberIds") as? List<*>).orEmpty()) {
            throw StudyDataException(ErrorCode.FORBIDDEN)
        }
    }

    override fun observeConversations(): Flow<ConversationListing> = callbackFlow {
        val authListener = FirebaseAuth.AuthStateListener {
            if (it.currentUser?.uid != userId || it.currentUser?.isAnonymous != false) close(StudyDataException(ErrorCode.UNAUTHENTICATED))
        }
        try {
            requireSession()
            val query = rooms.whereArrayContains("memberIds", userId)
            // Prefer server authorization. Offline, only cached rooms listing this UID are shown.
            try { query.get(Source.SERVER).await() } catch (failure: Exception) {
                if (failure.toErrorCode() != ErrorCode.OFFLINE) throw failure
                query.get(Source.CACHE).await()
            }
            requireSession()
            auth.addAuthStateListener(authListener)
            val registration = query.addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, failure ->
                if (failure != null) close(StudyDataException(failure.toErrorCode()))
                else if (auth.currentUser?.uid == userId && snapshot != null) {
                    trySend(ConversationListing(snapshot.documents.mapNotNull(::conversation)
                        .filter { userId in it.members }.sortedBy { it.title.lowercase() }, snapshot.metadata.isFromCache))
                }
            }
            awaitClose { registration.remove(); auth.removeAuthStateListener(authListener) }
        } catch (failure: CancellationException) { throw failure }
        catch (failure: Exception) { close(StudyDataException(failure.toErrorCode())) }
    }

    override fun observeConversation(id: String): Flow<Conversation> = callbackFlow {
        try {
            verifyMembership(id)
            val authListener = FirebaseAuth.AuthStateListener {
                if (it.currentUser?.uid != userId || it.currentUser?.isAnonymous != false) close(StudyDataException(ErrorCode.UNAUTHENTICATED))
            }
            auth.addAuthStateListener(authListener)
            val registration = rooms.document(id).addSnapshotListener { snapshot, failure ->
                if (failure != null) close(StudyDataException(failure.toErrorCode()))
                else if (auth.currentUser?.uid == userId) {
                    val room = snapshot?.let(::conversation)
                    if (room == null || userId !in room.members) close(StudyDataException(ErrorCode.FORBIDDEN))
                    else trySend(room)
                }
            }
            awaitClose { registration.remove(); auth.removeAuthStateListener(authListener) }
        } catch (failure: CancellationException) { throw failure }
        catch (failure: Exception) { close(StudyDataException(failure.toErrorCode())) }
    }

    override fun observeSnapshot(id: String): Flow<ChatSnapshot> = combine(messages(id), marker(id)) { batch, cursor ->
        ChatSnapshot(batch.messages, cursor, batch.offline)
    }

    private fun messages(id: String): Flow<MessageBatch> = callbackFlow {
        try {
            verifyMembership(id)
            val authListener = FirebaseAuth.AuthStateListener {
                if (it.currentUser?.uid != userId || it.currentUser?.isAnonymous != false) close(StudyDataException(ErrorCode.UNAUTHENTICATED))
            }
            auth.addAuthStateListener(authListener)
            val registration = rooms.document(id).collection("messages").orderBy("sequence")
                .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, failure ->
                    if (failure != null) close(StudyDataException(failure.toErrorCode()))
                    else if (auth.currentUser?.uid == userId && snapshot != null) {
                        val messages = snapshot.documents.mapNotNull { doc ->
                            val sequence = doc.getLong("sequence")?.takeIf { it > 0 } ?: return@mapNotNull null
                            val sender = doc.getString("senderId") ?: return@mapNotNull null
                            val text = doc.getString("text") ?: return@mapNotNull null
                            ChatMessage(doc.id, sender, text, MessagePosition(sequence, doc.id), parseFile(doc.get("attachment")),
                                parseDeck(doc.get("deck")))
                        }
                        trySend(MessageBatch(messages, snapshot.metadata.isFromCache))
                    }
                }
            awaitClose { registration.remove(); auth.removeAuthStateListener(authListener) }
        } catch (failure: CancellationException) { throw failure }
        catch (failure: Exception) { close(StudyDataException(failure.toErrorCode())) }
    }

    private fun marker(id: String): Flow<MessagePosition?> = callbackFlow {
        try {
            verifyMembership(id)
            val authListener = FirebaseAuth.AuthStateListener {
                if (it.currentUser?.uid != userId || it.currentUser?.isAnonymous != false) close(StudyDataException(ErrorCode.UNAUTHENTICATED))
            }
            auth.addAuthStateListener(authListener)
            val registration = readMarker(id).addSnapshotListener { snapshot, failure ->
                if (failure != null) close(StudyDataException(failure.toErrorCode()))
                else if (auth.currentUser?.uid == userId) trySend(snapshot?.let(::position))
            }
            awaitClose { registration.remove(); auth.removeAuthStateListener(authListener) }
        } catch (failure: CancellationException) { throw failure }
        catch (failure: Exception) { close(StudyDataException(failure.toErrorCode())) }
    }

    override fun observeOutbox(id: String): Flow<List<PendingMessage>> = outbox.observe(userId, workspaceId, id).map { rows ->
        requireSession()
        rows.map { PendingMessage(it.messageId, it.roomId, it.text, it.error?.let { code ->
            ErrorCode.entries.firstOrNull { entry -> entry.name == code } ?: ErrorCode.UNAVAILABLE
        }) }
    }

    override suspend fun createConversation(title: String, members: List<String>, requestId: String): String = call {
        requireSession()
        if (!ChatValidation.validId(requestId)) throw StudyDataException(ErrorCode.INVALID_INPUT)
        val safeMembers = ChatValidation.members(userId, members) ?: throw StudyDataException(ErrorCode.INVALID_INPUT)
        val cleanTitle = title.trim().takeIf { it.isNotEmpty() } ?: throw StudyDataException(ErrorCode.INVALID_INPUT)
        val ref = rooms.document(requestId)
        try {
            val confirmed = withTimeoutOrNull(8_000) {
                firestore.runTransaction { tx ->
                    tx.set(ref, mapOf("title" to cleanTitle, "memberIds" to safeMembers, "createdBy" to userId,
                        "createdAt" to FieldValue.serverTimestamp(), "lastSequence" to 0L, "lastMessageId" to ""))
                }.await()
                true
            } ?: false
            if (!confirmed) throw StudyDataException(ErrorCode.UNAVAILABLE)
        } catch (failure: CancellationException) { throw failure }
        catch (failure: Exception) {
            // An earlier timed-out attempt may have committed; retry the same room ID.
            if (failure.toErrorCode() != ErrorCode.FORBIDDEN && failure.toErrorCode() != ErrorCode.CONFLICT) throw failure
            val existing = try { ref.get(Source.SERVER).await() } catch (read: CancellationException) { throw read }
                catch (_: Exception) { throw failure }
            if (existing.getString("createdBy") != userId || existing.getString("title") != cleanTitle ||
                existing.get("memberIds") != safeMembers) throw StudyDataException(ErrorCode.CONFLICT)
        }
        requireSession()
        ref.id
    }

    override suspend fun enqueue(roomId: String, text: String) {
        call {
            requireSession()
            if (!ChatValidation.validId(roomId)) throw StudyDataException(ErrorCode.INVALID_INPUT)
            val cleanText = ChatValidation.message(text) ?: throw StudyDataException(ErrorCode.INVALID_INPUT)
            val row = OutgoingText(userId, workspaceId, UUID.randomUUID().toString(), roomId, cleanText, System.currentTimeMillis())
            outbox.insert(row)
            retry(roomId, row.messageId)
        }
    }

    override suspend fun retryPending() {
        requireSession()
        outbox.all(userId, workspaceId).forEach { retry(it.roomId, it.messageId) }
    }

    override suspend fun retry(roomId: String, messageId: String) = sendLock.withLock {
        requireSession()
        val row = outbox.find(userId, workspaceId, roomId, messageId) ?: return@withLock
        outbox.setError(userId, workspaceId, messageId, null)
        try {
            val room = rooms.document(roomId)
            val ref = room.collection("messages").document(messageId)
            val committed = withTimeoutOrNull(8_000) {
                var sent = false
                var contentionRetries = 0
                while (!sent) {
                    val observedSequence = AtomicLong(-1)
                    try {
                        firestore.runTransaction { tx ->
                            val existing = tx.get(ref)
                            if (existing.exists()) {
                                if (existing.getString("senderId") != userId || existing.getString("text") != row.text) {
                                    throw StudyDataException(ErrorCode.CONFLICT)
                                }
                            } else {
                                val previous = tx.get(room).getLong("lastSequence")
                                    ?: throw StudyDataException(ErrorCode.UNAVAILABLE)
                                if (previous < 0 || previous == Long.MAX_VALUE) throw StudyDataException(ErrorCode.UNAVAILABLE)
                                observedSequence.set(previous)
                                val sequence = previous + 1
                                tx.set(ref, mapOf("senderId" to userId, "text" to row.text,
                                    "sentAt" to FieldValue.serverTimestamp(), "sequence" to sequence))
                                tx.update(room, mapOf("lastSequence" to sequence, "lastMessageId" to messageId))
                            }
                        }.await()
                        sent = true
                    } catch (failure: FirebaseFirestoreException) {
                        if (failure.code != FirebaseFirestoreException.Code.PERMISSION_DENIED || observedSequence.get() < 0) {
                            throw failure
                        }
                        // Some backends evaluate Rules against the newly committed room before reporting a stale read.
                        // Retry only after a server read confirms this user is still a member and the counter advanced.
                        val current = room.get(Source.SERVER).await()
                        requireSession()
                        val members = (current.get("memberIds") as? List<*>).orEmpty()
                        val latest = current.getLong("lastSequence") ?: throw failure
                        if (userId !in members || latest <= observedSequence.get()) throw failure
                        if (++contentionRetries > 3) throw StudyDataException(ErrorCode.UNAVAILABLE)
                        delay(50L * contentionRetries)
                    }
                }
                true
            } ?: false
            // A timeout does not prove the device is offline or that the server rejected the write.
            if (!committed) throw StudyDataException(ErrorCode.UNAVAILABLE)
            requireSession()
            outbox.delete(userId, workspaceId, messageId)
        } catch (failure: CancellationException) { throw failure }
        catch (failure: Exception) {
            outbox.setError(userId, workspaceId, messageId, failure.toErrorCode().name)
        }
    }

    override suspend fun markRead(roomId: String, position: MessagePosition) = call {
        requireSession()
        val ref = readMarker(roomId)
        firestore.runTransaction { tx ->
            val previous = position(tx.get(ref))
            if (previous == null || position > previous) {
                tx.set(ref, mapOf("sequence" to position.sequence, "messageId" to position.messageId))
            }
        }.await()
        requireSession()
    }

    /** Publish only after upload. The caller keeps the same message ID across retries. */
    suspend fun publishFile(roomId: String, messageId: String, file: ChatFile) {
        if (!file.isValid()) throw StudyDataException(ErrorCode.INVALID_INPUT)
        publishPayload(roomId, messageId, file.name, "attachment", file.toMap())
    }

    suspend fun publishDeck(roomId: String, messageId: String, deck: ChatDeck) {
        if (!deck.isValid()) throw StudyDataException(ErrorCode.INVALID_INPUT)
        publishPayload(roomId, messageId, deck.title, "deck", deck.toMap())
    }

    private suspend fun publishPayload(roomId: String, messageId: String, text: String,
        field: String, metadata: Map<String, Any>) = sendLock.withLock {
        requireSession()
        if (!ChatValidation.validId(roomId) || !ChatValidation.validId(messageId))
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        val room = rooms.document(roomId)
        val ref = room.collection("messages").document(messageId)
        val committed = withTimeoutOrNull(8_000) {
            var sent = false
            var contentionRetries = 0
            while (!sent) {
                val observed = AtomicLong(-1)
                try {
                    firestore.runTransaction { tx ->
                        val previousMessage = tx.get(ref)
                        if (previousMessage.exists()) {
                            if (previousMessage.getString("senderId") != userId ||
                                previousMessage.getString("text") != text || previousMessage.get(field) != metadata)
                                throw StudyDataException(ErrorCode.CONFLICT)
                        } else {
                            val previous = tx.get(room).getLong("lastSequence") ?: throw StudyDataException(ErrorCode.UNAVAILABLE)
                            if (previous < 0 || previous == Long.MAX_VALUE) throw StudyDataException(ErrorCode.UNAVAILABLE)
                            observed.set(previous)
                            val sequence = previous + 1
                            tx.set(ref, mapOf("senderId" to userId, "text" to text,
                                "sentAt" to FieldValue.serverTimestamp(), "sequence" to sequence, field to metadata))
                            tx.update(room, mapOf("lastSequence" to sequence, "lastMessageId" to messageId))
                        }
                    }.await()
                    sent = true
                } catch (failure: FirebaseFirestoreException) {
                    if (failure.code != FirebaseFirestoreException.Code.PERMISSION_DENIED || observed.get() < 0) throw failure
                    val current = room.get(Source.SERVER).await()
                    requireSession()
                    if (userId !in (current.get("memberIds") as? List<*>).orEmpty() ||
                        (current.getLong("lastSequence") ?: -1) <= observed.get()) throw failure
                    if (++contentionRetries > 3) throw StudyDataException(ErrorCode.UNAVAILABLE)
                    delay(50L * contentionRetries)
                }
            }
            true
        } ?: false
        if (!committed) throw StudyDataException(ErrorCode.UNAVAILABLE)
        requireSession()
    }

    private suspend fun <T> call(block: suspend () -> T): T = try { block() }
    catch (failure: CancellationException) { throw failure }
    catch (failure: Exception) { throw StudyDataException(failure.toErrorCode()) }

    private fun readMarker(roomId: String) = rooms.document(roomId).collection("readMarkers").document(userId)
        .collection("workspaces").document(workspaceId)

    private fun conversation(doc: DocumentSnapshot): Conversation? {
        val title = doc.getString("title") ?: return null
        val members = (doc.get("memberIds") as? List<*>)?.filterIsInstance<String>() ?: return null
        return Conversation(doc.id, title, members)
    }

    private fun position(doc: DocumentSnapshot): MessagePosition? {
        val sequence = doc.getLong("sequence")?.takeIf { it > 0 } ?: return null
        val id = doc.getString("messageId") ?: return null
        return MessagePosition(sequence, id)
    }
}

internal fun ChatFile.toMap(): Map<String, Any> = mapOf(
    "id" to attachmentId, "name" to name, "mime" to type.mime, "sizeBytes" to sizeBytes, "sha256" to sha256,
)

internal fun parseFile(value: Any?): ChatFile? {
    val map = value as? Map<*, *> ?: return null
    val file = ChatFile(
        map["id"] as? String ?: return null,
        map["name"] as? String ?: return null,
        ChatFileType.fromMime(map["mime"] as? String ?: return null) ?: return null,
        map["sizeBytes"] as? Long ?: return null,
        map["sha256"] as? String ?: return null,
    )
    return file.takeIf { it.isValid() }
}

internal fun ChatDeck.toMap(): Map<String, Any> = mapOf("title" to title, "topic" to topic,
    "cards" to cards.map { mapOf("question" to it.question, "answer" to it.answer) })

internal fun parseDeck(value: Any?): ChatDeck? {
    val map = value as? Map<*, *> ?: return null
    if (map.keys != setOf("title", "topic", "cards")) return null
    val cards = (map["cards"] as? List<*>)?.map { raw ->
        val card = raw as? Map<*, *> ?: return null
        if (card.keys != setOf("question", "answer")) return null
        ChatCard(card["question"] as? String ?: return null, card["answer"] as? String ?: return null)
    } ?: return null
    return ChatDeck(map["title"] as? String ?: return null, map["topic"] as? String ?: return null, cards)
        .takeIf { it.isValid() }
}
