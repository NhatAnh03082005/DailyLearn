package com.example.dailylearn.feature.groupchat

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.domain.repository.AttachmentDocumentImporter
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.groupchat.data.ChatFileOutboxDatabase
import com.example.dailylearn.feature.groupchat.data.ChatFileStaging
import com.example.dailylearn.feature.groupchat.data.ChatOutboxDatabase
import com.example.dailylearn.feature.groupchat.data.FirebaseChatFiles
import com.example.dailylearn.feature.groupchat.data.FirestoreGroupChat
import com.example.dailylearn.feature.groupchat.data.OutgoingDeck
import com.example.dailylearn.feature.groupchat.data.OutgoingFile
import com.example.dailylearn.feature.groupchat.data.toMap
import com.example.dailylearn.feature.groupchat.domain.ChatCard
import com.example.dailylearn.feature.groupchat.domain.ChatDeck
import com.example.dailylearn.feature.groupchat.domain.ChatDeckAccess
import com.example.dailylearn.feature.groupchat.domain.ChatFileType
import com.example.dailylearn.feature.groupchat.domain.ShareableDeck
import com.google.firebase.firestore.Source
import com.google.firebase.storage.StorageMetadata
import java.io.File
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The host cuts and restores the Firestore TCP proxy; see tools/test_chat_network.py. */
class ChatAttachmentNetworkTest {
    @Test fun storageDisconnectKeepsTheQueuedFile() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("chatNetworkCut") == "true")
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val auth = FirebaseEnvironment.auth(context)
        val firestore = FirebaseEnvironment.firestore(context)
        val storage = FirebaseEnvironment.storage(context)
        val previousOperationTimeout = storage.maxOperationRetryTimeMillis
        val previousUploadTimeout = storage.maxUploadRetryTimeMillis
        storage.maxOperationRetryTimeMillis = 3_000
        storage.maxUploadRetryTimeMillis = 3_000
        val textDb = Room.inMemoryDatabaseBuilder(context, ChatOutboxDatabase::class.java).build()
        val fileDb = Room.inMemoryDatabaseBuilder(context, ChatFileOutboxDatabase::class.java).build()
        val suffix = UUID.randomUUID().toString()
        val messageId = UUID.randomUUID().toString()
        val source = File(context.noBackupFilesDir, "chat-file-outbox/$messageId")
        val midUpload = InstrumentationRegistry.getArguments().getString("chatNetworkMidUpload") == "true"
        val decks = object : ChatDeckAccess {
            override suspend fun list() = emptyList<ShareableDeck>()
            override suspend fun read(id: String): ChatDeck = error("unused")
            override suspend fun import(importId: String, deck: ChatDeck): Boolean = error("unused")
        }
        val importer = object : AttachmentDocumentImporter {
            override suspend fun import(session: StudySession, request: com.example.dailylearn.core.domain.repository.DocumentImportRequest,
                file: com.example.dailylearn.core.domain.repository.LocalFileRef): com.example.dailylearn.core.domain.repository.DocumentImportResult = error("unused")
        }
        try {
            val uid = requireNotNull(auth.createUserWithEmailAndPassword("storage-$suffix@example.invalid", "test-$suffix").await().user).uid
            val session = StudySession(uid, "Test", "workspace", "Workspace")
            val chat = FirestoreGroupChat(uid, session.workspaceId, auth, firestore, textDb.outbox())
            val room = chat.createConversation("Storage retry", listOf("partner-$suffix"))
            source.parentFile!!.mkdirs()
            val bytes = if (midUpload) ByteArray(2 * 1024 * 1024) { 42 }.apply {
                "%PDF-1.7\n".toByteArray().copyInto(this)
            } else "%PDF-1.7\nretry".toByteArray()
            val file = ChatFileStaging.copy(bytes.inputStream(), source,
                UUID.randomUUID().toString(), "retry.pdf", ChatFileType.PDF)
            fileDb.outbox().insert(OutgoingFile(uid, session.workspaceId, room, messageId, file.attachmentId,
                file.name, file.type.mime, file.sizeBytes, file.sha256, 1))
            val repository = FirebaseChatFiles(context, session, auth, firestore, storage, chat, fileDb.outbox(), importer, decks)
            if (!midUpload) {
                Log.i("ChatNetworkTest", "CUT_REVERSE")
                delay(5_000)
            }
            withTimeout(30_000) { repository.retry(room, messageId) }
            assertNotNull(fileDb.outbox().find(uid, session.workspaceId, room, messageId)?.error)
            assertTrue(source.exists())
            assertTrue(!firestore.collection("studyConversations").document(room).collection("messages")
                .document(messageId).get(Source.SERVER).await().exists())
            Log.i("ChatNetworkTest", "RESTORE_REVERSE")
            withTimeout(45_000) {
                while (fileDb.outbox().find(uid, session.workspaceId, room, messageId) != null) {
                    repository.retry(room, messageId)
                    delay(500)
                }
            }
            repository.retry(room, messageId)
            val messages = withTimeout(20_000) { chat.observeSnapshot(room).first { it.messages.isNotEmpty() } }.messages
            assertEquals(1, messages.size)
            assertEquals(messageId, messages.single().id)
            assertEquals(file, messages.single().file)
            assertTrue(!source.exists())
        } finally {
            storage.maxOperationRetryTimeMillis = previousOperationTimeout
            storage.maxUploadRetryTimeMillis = previousUploadTimeout
            auth.signOut()
            textDb.close()
            fileDb.close()
            source.delete()
        }
        Unit
    }

    @Test fun uploadedFileAndDeckKeepTheirIdsAcrossDisconnect() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("chatNetworkCut") == "true")
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val auth = FirebaseEnvironment.auth(context)
        val firestore = FirebaseEnvironment.firestore(context)
        val storage = FirebaseEnvironment.storage(context)
        val textDb = Room.inMemoryDatabaseBuilder(context, ChatOutboxDatabase::class.java).build()
        val fileDb = Room.inMemoryDatabaseBuilder(context, ChatFileOutboxDatabase::class.java).build()
        val suffix = UUID.randomUUID().toString()
        val messageId = UUID.randomUUID().toString()
        val deckId = UUID.randomUUID().toString()
        val source = File(context.noBackupFilesDir, "chat-file-outbox/$messageId")
        val decks = object : ChatDeckAccess {
            override suspend fun list() = emptyList<ShareableDeck>()
            override suspend fun read(id: String): ChatDeck = error("unused")
            override suspend fun import(importId: String, deck: ChatDeck): Boolean = error("unused")
        }
        val importer = object : AttachmentDocumentImporter {
            override suspend fun import(session: StudySession, request: com.example.dailylearn.core.domain.repository.DocumentImportRequest,
                file: com.example.dailylearn.core.domain.repository.LocalFileRef): com.example.dailylearn.core.domain.repository.DocumentImportResult = error("unused")
        }
        try {
            val uid = requireNotNull(auth.createUserWithEmailAndPassword("attachment-$suffix@example.invalid", "test-$suffix").await().user).uid
            val session = StudySession(uid, "Test", "workspace", "Workspace")
            val chat = FirestoreGroupChat(uid, session.workspaceId, auth, firestore, textDb.outbox())
            val room = chat.createConversation("Retry", listOf("partner-$suffix"))
            source.parentFile!!.mkdirs()
            val bytes = "%PDF-1.7\nretry".toByteArray()
            val file = ChatFileStaging.copy(bytes.inputStream(), source, UUID.randomUUID().toString(), "retry.pdf", ChatFileType.PDF)
            val ref = storage.reference.child("studyChatAttachments/$room/$messageId/${file.attachmentId}/$uid")
            ref.putBytes(bytes, StorageMetadata.Builder().setContentType(file.type.mime)
                .setCustomMetadata("sha256", file.sha256).build()).await()
            fileDb.outbox().insert(OutgoingFile(uid, session.workspaceId, room, messageId, file.attachmentId,
                file.name, file.type.mime, file.sizeBytes, file.sha256, 1))
            val deck = ChatDeck("Retry deck", "Study", listOf(ChatCard("Question?", "Answer")))
            fileDb.outbox().insertDeck(OutgoingDeck(uid, session.workspaceId, room, deckId, deck.title,
                JSONObject(deck.toMap()).toString(), 2))
            val repository = FirebaseChatFiles(context, session, auth, firestore, storage, chat, fileDb.outbox(), importer, decks)

            Log.i("ChatNetworkTest", "CUT_REVERSE")
            delay(5_000)
            withTimeout(30_000) { repository.retry(room, messageId) }
            withTimeout(30_000) { repository.retry(room, deckId) }
            assertNotNull(fileDb.outbox().find(uid, session.workspaceId, room, messageId)?.error)
            assertNotNull(fileDb.outbox().findDeck(uid, session.workspaceId, room, deckId)?.error)
            assertTrue(source.exists())

            Log.i("ChatNetworkTest", "RESTORE_REVERSE")
            withTimeout(45_000) {
                while (true) {
                    val connected = try {
                        withTimeout(5_000) { firestore.collection("studyConversations").document(room).get(Source.SERVER).await() }
                        true
                    } catch (_: kotlinx.coroutines.TimeoutCancellationException) { false }
                    catch (_: com.google.firebase.firestore.FirebaseFirestoreException) { false }
                    if (connected) break
                    delay(500)
                }
            }
            repository.retry(room, messageId)
            repository.retry(room, deckId)
            repository.retry(room, messageId)
            repository.retry(room, deckId)
            assertTrue(fileDb.outbox().find(uid, session.workspaceId, room, messageId) == null)
            assertTrue(fileDb.outbox().findDeck(uid, session.workspaceId, room, deckId) == null)
            val messages = withTimeout(20_000) { chat.observeSnapshot(room).first { it.messages.size == 2 } }.messages
            assertEquals(setOf(messageId, deckId), messages.map { it.id }.toSet())
            assertTrue(messages.single { it.id == messageId }.file == file)
            assertTrue(messages.single { it.id == deckId }.deck == deck)
        } finally {
            auth.signOut()
            textDb.close()
            fileDb.close()
            source.delete()
        }
        Unit
    }
}
