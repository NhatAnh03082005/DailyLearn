package com.example.dailylearn.feature.groupchat.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.AttachmentDocumentImporter
import com.example.dailylearn.core.domain.repository.DocumentImportRequest
import com.example.dailylearn.core.domain.repository.LocalFileRef
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.groupchat.domain.ChatFile
import com.example.dailylearn.feature.groupchat.domain.ChatDeck
import com.example.dailylearn.feature.groupchat.domain.ChatCard
import com.example.dailylearn.feature.groupchat.domain.ChatDeckAccess
import com.example.dailylearn.feature.groupchat.domain.ShareableDeck
import com.example.dailylearn.feature.groupchat.domain.ChatFileRepository
import com.example.dailylearn.feature.groupchat.domain.ChatFileType
import com.example.dailylearn.feature.groupchat.domain.ChatMessage
import com.example.dailylearn.feature.groupchat.domain.ChatValidation
import com.example.dailylearn.feature.groupchat.domain.PendingChatFile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import org.json.JSONObject
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class FirebaseChatFiles(
    context: Context,
    private val session: StudySession,
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val storage: FirebaseStorage,
    private val chat: FirestoreGroupChat,
    private val outbox: ChatFileOutboxDao,
    private val importer: AttachmentDocumentImporter,
    private val decks: ChatDeckAccess,
) : ChatFileRepository {
    private val app = context.applicationContext
    private val outgoingDir = File(app.noBackupFilesDir, "chat-file-outbox")
    private val importDir = File(app.cacheDir, "chat-attachments")
    private val viewDir = File(app.cacheDir, "chat-view")
    private val sendLock = Mutex()

    private fun requireSession() {
        if (auth.currentUser?.uid != session.userId || auth.currentUser?.isAnonymous != false)
            throw StudyDataException(ErrorCode.UNAUTHENTICATED)
    }

    private suspend fun requireMember(roomId: String) {
        requireSession()
        if (!ChatValidation.validId(roomId)) throw StudyDataException(ErrorCode.INVALID_INPUT)
        val room = firestore.collection("studyConversations").document(roomId).get(Source.SERVER).await()
        requireSession()
        if (session.userId !in (room.get("memberIds") as? List<*>).orEmpty()) throw StudyDataException(ErrorCode.FORBIDDEN)
    }

    override fun observePending(roomId: String): Flow<List<PendingChatFile>> =
        combine(outbox.observe(session.userId, session.workspaceId, roomId),
            outbox.observeDecks(session.userId, session.workspaceId, roomId)) { rows, deckRows ->
            requireSession()
            rows.map { PendingChatFile(it.messageId, it.name,
                it.error?.let { error -> ErrorCode.entries.firstOrNull { code -> code.name == error } ?: ErrorCode.UNAVAILABLE }) } +
                deckRows.map { PendingChatFile(it.messageId, it.title,
                    it.error?.let { error -> ErrorCode.entries.firstOrNull { code -> code.name == error } ?: ErrorCode.UNAVAILABLE }) }
        }

    override suspend fun send(roomId: String, contentUri: String) = withContext(Dispatchers.IO) {
        try {
            requireMember(roomId)
            val uri = Uri.parse(contentUri)
            if (uri.scheme != "content") throw StudyDataException(ErrorCode.INVALID_INPUT)
            val type = ChatFileType.fromMime(app.contentResolver.getType(uri).orEmpty())
                ?: throw StudyDataException(ErrorCode.INVALID_INPUT)
            val displayName = app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }.orEmpty()
            val name = displayName.replace(Regex("[/\\\\\\p{Cntrl}]"), "_").trim().take(255)
                .ifEmpty { "attachment" }
            val messageId = UUID.randomUUID().toString()
            val attachmentId = UUID.randomUUID().toString()
            outgoingDir.mkdirs()
            val destination = File(outgoingDir, messageId)
            var queued = false
            try {
                val file = app.contentResolver.openInputStream(uri)?.use {
                    ChatFileStaging.copy(it, destination, attachmentId, name, type)
                } ?: throw StudyDataException(ErrorCode.NOT_FOUND)
                requireSession()
                outbox.insert(OutgoingFile(session.userId, session.workspaceId, roomId, messageId,
                    file.attachmentId, file.name, file.type.mime, file.sizeBytes, file.sha256, System.currentTimeMillis()))
                queued = true
            } finally { if (!queued) destination.delete() }
            retry(roomId, messageId)
        } catch (failure: CancellationException) { throw failure }
        catch (failure: IllegalArgumentException) { throw StudyDataException(ErrorCode.INVALID_INPUT) }
        catch (failure: Exception) { throw StudyDataException(failure.toErrorCode()) }
    }

    override suspend fun retry(roomId: String, messageId: String) = withContext(Dispatchers.IO) {
        sendLock.withLock {
            requireSession()
            val row = outbox.find(session.userId, session.workspaceId, roomId, messageId)
            if (row == null) {
                retryDeck(roomId, messageId)
                return@withLock
            }
            outbox.setError(session.userId, session.workspaceId, messageId, null)
            try {
                requireMember(roomId)
                val file = row.file()
                val source = File(outgoingDir, messageId)
                if (!source.isFile || source.length() != file.sizeBytes) throw StudyDataException(ErrorCode.NOT_FOUND)
                val ref = storage.reference.child(path(roomId, messageId, file.attachmentId, session.userId))
                val existing = try { ref.metadata.await() } catch (failure: StorageException) {
                    if (failure.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND) null else throw failure
                }
                if (existing == null) {
                    val metadata = StorageMetadata.Builder().setContentType(file.type.mime)
                        .setCustomMetadata("sha256", file.sha256).build()
                    val upload = ref.putFile(Uri.fromFile(source), metadata)
                    try { upload.await() } finally { if (!upload.isComplete) upload.cancel() }
                } else if (existing.sizeBytes != file.sizeBytes || existing.contentType != file.type.mime ||
                    existing.getCustomMetadata("sha256") != file.sha256) throw StudyDataException(ErrorCode.CONFLICT)
                requireSession()
                chat.publishFile(roomId, messageId, file)
                outbox.delete(session.userId, session.workspaceId, messageId)
                source.delete()
            } catch (failure: CancellationException) { throw failure }
            catch (failure: Exception) { outbox.setError(session.userId, session.workspaceId, messageId, failure.toErrorCode().name) }
        }
    }

    override suspend fun discardPending(roomId: String, messageId: String) = withContext(Dispatchers.IO) {
        sendLock.withLock {
            requireSession()
            if (outbox.find(session.userId, session.workspaceId, roomId, messageId) != null) {
                outbox.delete(session.userId, session.workspaceId, messageId)
                File(outgoingDir, messageId).delete()
            }
            if (outbox.findDeck(session.userId, session.workspaceId, roomId, messageId) != null)
                outbox.deleteDeck(session.userId, session.workspaceId, messageId)
        }
    }

    override suspend fun availableDecks(): List<ShareableDeck> { requireSession(); return decks.list().also { requireSession() } }
    override suspend fun previewDeck(id: String): ChatDeck { requireSession(); return decks.read(id).also { requireSession() } }

    override suspend fun sendDeck(roomId: String, deck: ChatDeck) {
        try {
            requireMember(roomId)
            if (!deck.isValid()) throw StudyDataException(ErrorCode.INVALID_INPUT)
            val id = UUID.randomUUID().toString()
            outbox.insertDeck(OutgoingDeck(session.userId, session.workspaceId, roomId, id, deck.title,
                JSONObject(deck.toMap()).toString(), System.currentTimeMillis()))
            retry(roomId, id)
        } catch (failure: CancellationException) { throw failure }
        catch (failure: Exception) { throw StudyDataException(failure.toErrorCode()) }
    }

    private suspend fun retryDeck(roomId: String, messageId: String) {
        val row = outbox.findDeck(session.userId, session.workspaceId, roomId, messageId) ?: return
        outbox.setDeckError(session.userId, session.workspaceId, messageId, null)
        try {
            requireMember(roomId)
            val json = JSONObject(row.payload)
            val cards = json.getJSONArray("cards")
            val deck = ChatDeck(json.getString("title"), json.getString("topic"), (0 until cards.length()).map {
                val card = cards.getJSONObject(it)
                ChatCard(card.getString("question"), card.getString("answer"))
            })
            chat.publishDeck(roomId, messageId, deck)
            requireSession()
            outbox.deleteDeck(session.userId, session.workspaceId, messageId)
        } catch (failure: CancellationException) { throw failure }
        catch (failure: Exception) { outbox.setDeckError(session.userId, session.workspaceId, messageId, failure.toErrorCode().name) }
    }

    override suspend fun importDeck(roomId: String, message: ChatMessage): Boolean {
        try {
            requireMember(roomId)
            val remote = firestore.collection("studyConversations").document(roomId).collection("messages")
                .document(message.id).get(Source.SERVER).await()
            val deck = parseDeck(remote.get("deck")) ?: throw StudyDataException(ErrorCode.INVALID_INPUT)
            if (remote.getString("senderId") != message.senderId || deck != message.deck) throw StudyDataException(ErrorCode.CONFLICT)
            val importId = UUID.nameUUIDFromBytes("$roomId\u0000${message.id}".toByteArray(Charsets.UTF_8)).toString()
            requireMember(roomId)
            return decks.import(importId, deck).also { requireSession() }
        } catch (failure: CancellationException) { throw failure }
        catch (failure: Exception) { throw StudyDataException(failure.toErrorCode()) }
    }

    private suspend fun downloadChecked(roomId: String, message: ChatMessage, directory: File): Pair<ChatFile, File> {
            requireMember(roomId)
            val remote = firestore.collection("studyConversations").document(roomId).collection("messages")
                .document(message.id).get(Source.SERVER).await()
            val file = parseFile(remote.get("attachment")) ?: throw StudyDataException(ErrorCode.INVALID_INPUT)
            if (remote.getString("senderId") != message.senderId || file != message.file)
                throw StudyDataException(ErrorCode.CONFLICT)
            val ref = storage.reference.child(path(roomId, message.id, file.attachmentId, message.senderId))
            val metadata = ref.metadata.await()
            if (metadata.sizeBytes != file.sizeBytes || metadata.contentType != file.type.mime ||
                metadata.getCustomMetadata("sha256") != file.sha256) throw StudyDataException(ErrorCode.CONFLICT)
            directory.mkdirs()
            val raw = File.createTempFile("download-", ".tmp", app.cacheDir)
            val extension = when (file.type) {
                ChatFileType.PDF -> "pdf"
                ChatFileType.JPEG -> "jpg"
                ChatFileType.PNG -> "png"
                ChatFileType.WEBP -> "webp"
            }
            val checked = File(directory, "${UUID.randomUUID()}.$extension")
            try {
                val download = ref.getFile(raw)
                try { download.await() } finally { if (!download.isComplete) download.cancel() }
                val verified = raw.inputStream().use { ChatFileStaging.copy(it, checked, file.attachmentId, file.name, file.type) }
                if (verified != file) throw StudyDataException(ErrorCode.CONFLICT)
                requireMember(roomId)
                return file to checked
            } catch (failure: Exception) { checked.delete(); throw failure }
            finally { raw.delete() }
    }

    override suspend fun prepareOpen(roomId: String, message: ChatMessage): String = withContext(Dispatchers.IO) {
        try {
            viewDir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 24 * 60 * 60 * 1000L }
                ?.forEach(File::delete)
            downloadChecked(roomId, message, viewDir).second.absolutePath
        } catch (failure: CancellationException) { throw failure }
        catch (failure: IllegalArgumentException) { throw StudyDataException(ErrorCode.INVALID_INPUT) }
        catch (failure: Exception) { throw StudyDataException(failure.toErrorCode()) }
    }

    override suspend fun importPdf(roomId: String, message: ChatMessage): Boolean = withContext(Dispatchers.IO) {
        try {
            if (message.file?.type != ChatFileType.PDF) throw StudyDataException(ErrorCode.INVALID_INPUT)
            val (file, checked) = downloadChecked(roomId, message, importDir)
            try {
                importer.import(session, DocumentImportRequest(
                    importId = "chat-${message.id}-${file.attachmentId}", conversationId = roomId,
                    messageId = message.id, attachmentId = file.attachmentId, fileName = file.name,
                    mimeType = file.type.mime, sizeBytes = file.sizeBytes,
                ), LocalFileRef(checked.absolutePath)).alreadyImported
            } finally { checked.delete() }
        } catch (failure: CancellationException) { throw failure }
        catch (failure: IllegalArgumentException) { throw StudyDataException(ErrorCode.INVALID_INPUT) }
        catch (failure: Exception) { throw StudyDataException(failure.toErrorCode()) }
    }

    private fun OutgoingFile.file() = ChatFile(attachmentId, name,
        ChatFileType.fromMime(mime) ?: throw StudyDataException(ErrorCode.INVALID_INPUT), sizeBytes, sha256)
        .also { if (!it.isValid()) throw StudyDataException(ErrorCode.INVALID_INPUT) }

    private fun path(roomId: String, messageId: String, attachmentId: String, ownerId: String) =
        "studyChatAttachments/$roomId/$messageId/$attachmentId/$ownerId"
}
