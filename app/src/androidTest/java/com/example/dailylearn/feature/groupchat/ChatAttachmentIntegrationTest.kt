package com.example.dailylearn.feature.groupchat

import android.content.Context
import androidx.room.Room
import androidx.core.content.FileProvider
import android.content.ContentValues
import android.provider.MediaStore
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.di.GroupChatModule
import com.example.dailylearn.feature.flashcard.data.deckStore
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.groupchat.data.ChatOutboxDatabase
import com.example.dailylearn.feature.groupchat.data.FirestoreGroupChat
import com.example.dailylearn.feature.groupchat.data.ChatFileOutboxDatabase
import com.example.dailylearn.feature.groupchat.data.FirebaseChatFiles
import com.example.dailylearn.feature.groupchat.data.OutgoingFile
import com.example.dailylearn.feature.groupchat.data.OutgoingDeck
import com.example.dailylearn.feature.groupchat.domain.ChatDeckAccess
import com.example.dailylearn.feature.groupchat.domain.ShareableDeck
import com.example.dailylearn.core.domain.repository.AttachmentDocumentImporter
import com.example.dailylearn.core.domain.repository.DocumentImportRequest
import com.example.dailylearn.core.domain.repository.DocumentImportResult
import com.example.dailylearn.core.domain.repository.LocalFileRef
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.core.model.IndexStatus
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import com.example.dailylearn.feature.groupchat.domain.ChatFile
import com.example.dailylearn.feature.groupchat.domain.ChatFileType
import com.example.dailylearn.feature.groupchat.domain.ChatCard
import com.example.dailylearn.feature.groupchat.domain.ChatDeck
import com.google.firebase.storage.StorageMetadata
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class ChatAttachmentIntegrationTest {
    @Test fun attachmentOutboxSurvivesRestartAndIsScopedToSession() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "attachment-test-${UUID.randomUUID()}.db"
        var db = Room.databaseBuilder(context, ChatFileOutboxDatabase::class.java, name).build()
        try {
            db.outbox().insert(OutgoingFile("alice", "work", "room", "file", "attachment", "x.pdf", "application/pdf", 5, "a".repeat(64), 1))
            db.outbox().insertDeck(OutgoingDeck("alice", "work", "room", "deck", "title", "{}", 2))
            db.close()
            db = Room.databaseBuilder(context, ChatFileOutboxDatabase::class.java, name).build()
            assertEquals("x.pdf", db.outbox().find("alice", "work", "room", "file")?.name)
            assertEquals("title", db.outbox().findDeck("alice", "work", "room", "deck")?.title)
            assertTrue(db.outbox().find("bob", "work", "room", "file") == null)
            assertTrue(db.outbox().findDeck("alice", "other", "room", "deck") == null)
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }

    @Test fun fileRepositoryPublishesAndImportsOnlyForMembers() = runBlocking {
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val auth = FirebaseEnvironment.auth(context)
        val firestore = FirebaseEnvironment.firestore(context)
        val storage = FirebaseEnvironment.storage(context)
        val textDb = Room.inMemoryDatabaseBuilder(context, ChatOutboxDatabase::class.java).build()
        val fileDb = Room.inMemoryDatabaseBuilder(context, ChatFileOutboxDatabase::class.java).build()
        val suffix = UUID.randomUUID().toString()
        val password = "Test-$suffix"
        suspend fun register(name: String) = requireNotNull(auth.createUserWithEmailAndPassword("$name-$suffix@example.invalid", password).await().user).uid
        suspend fun login(name: String) { auth.signInWithEmailAndPassword("$name-$suffix@example.invalid", password).await() }
        var imports = 0
        var deckImports = 0
        var firstImportId: String? = null
        val importer = object : AttachmentDocumentImporter {
            override suspend fun import(session: StudySession, request: DocumentImportRequest, file: LocalFileRef): DocumentImportResult {
                assertEquals(request.sizeBytes, File(file.path).length())
                imports++
                return DocumentImportResult("id", 1, UploadStatus.QUEUED, IndexStatus.PENDING, imports > 1)
            }
        }
        val shared = ChatDeck("Math", "Algebra", (1..12).map { ChatCard("2 + $it?", (2 + it).toString()) })
        val decks = object : ChatDeckAccess {
            override suspend fun list() = emptyList<ShareableDeck>()
            override suspend fun read(id: String): ChatDeck = error("unused")
            override suspend fun import(importId: String, deck: ChatDeck): Boolean {
                assertEquals(shared, deck)
                if (firstImportId == null) firstImportId = importId else assertEquals(firstImportId, importId)
                deckImports++
                return deckImports > 1
            }
        }
        try {
            val alice = register("alice")
            val bob = register("bob")
            val outsider = register("outsider")
            login("alice")
            val aliceChat = FirestoreGroupChat(alice, "workspace", auth, firestore, textDb.outbox())
            val room = aliceChat.createConversation("Repository", listOf(bob))
            val uri = requireNotNull(context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "test-$suffix.pdf")
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            }))
            context.contentResolver.openOutputStream(uri)!!.use { out ->
                context.assets.open("seminar/derivatives.pdf").use { it.copyTo(out) }
            }
            assertEquals("application/pdf", context.contentResolver.getType(uri))
            fun repo(uid: String, chat: FirestoreGroupChat) = FirebaseChatFiles(context,
                StudySession(uid, uid, "workspace", "Workspace"), auth, firestore, storage, chat, fileDb.outbox(), importer, decks)
            val sender = repo(alice, aliceChat)
            sender.send(room, uri.toString())
            val imageUri = requireNotNull(context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "test-$suffix.png")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            }))
            val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            try { context.contentResolver.openOutputStream(imageUri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            finally { bitmap.recycle() }
            sender.send(room, imageUri.toString())
            sender.sendDeck(room, shared)
            val pending = sender.observePending(room).first()
            assertTrue("Upload failed: $pending", pending.isEmpty())
            val snapshot = withTimeout(10_000) { aliceChat.observeSnapshot(room).first { state -> state.messages.count { it.file != null } == 2 } }
            val message = snapshot.messages.single { it.file?.type == ChatFileType.PDF }
            val imageMessage = snapshot.messages.single { it.file?.type == ChatFileType.PNG }
            val deckMessage = withTimeout(10_000) { aliceChat.observeSnapshot(room).first { snapshot -> snapshot.messages.any { it.deck != null } } }
                .messages.single { it.deck != null }
            login("bob")
            val bobChat = FirestoreGroupChat(bob, "workspace", auth, firestore, textDb.outbox())
            val receiver = repo(bob, bobChat)
            val prepared = File(receiver.prepareOpen(room, message))
            val openUri = FileProvider.getUriForFile(context, "${context.packageName}.chatfiles", prepared)
            assertEquals("application/pdf", context.contentResolver.getType(openUri))
            val preparedImage = File(receiver.prepareOpen(room, imageMessage))
            val openImage = FileProvider.getUriForFile(context, "${context.packageName}.chatfiles", preparedImage)
            assertEquals("image/png", context.contentResolver.getType(openImage))
            assertTrue(!receiver.importPdf(room, message))
            assertTrue(receiver.importPdf(room, message))
            assertTrue(!receiver.importDeck(room, deckMessage))
            assertTrue(receiver.importDeck(room, deckMessage))
            val session = StudySession(bob, "Bob", "workspace", "Workspace")
            val services = AccountServices.get(context)
            services.paths.workspace(bob, "workspace").set(mapOf("name" to "Workspace")).await()
            val integrated = GroupChatModule.files(context, session, bobChat)
            assertTrue(!integrated.importPdf(room, message))
            assertTrue(integrated.importPdf(room, message))
            assertTrue(!integrated.importDeck(room, deckMessage))
            assertTrue(integrated.importDeck(room, deckMessage))
            val store = deckStore(context)
            val imported = store.decks(session).single()
            assertEquals(shared.title, imported.title)
            assertEquals(shared.topic, imported.topic)
            assertEquals(shared.cards, imported.cards.map { ChatCard(it.question, it.answer) })
            assertTrue(imported.cards.all { it.citations.isEmpty() && it.dueAtMillis == null })
            store.remove(session, imported.id)
            assertTrue(!integrated.importDeck(room, deckMessage))
            val reimported = store.decks(session).single()
            assertTrue(reimported.id != imported.id)
            assertEquals(shared.cards, reimported.cards.map { ChatCard(it.question, it.answer) })
            withTimeout(45_000) {
                services.library.observeDocuments(session).first { docs -> docs.any { it.metadata.uploadStatus == UploadStatus.UPLOADED } }
            }
            login("outsider")
            val outsiderChat = FirestoreGroupChat(outsider, "workspace", auth, firestore, textDb.outbox())
            assertTrue(runCatching { repo(outsider, outsiderChat).importPdf(room, message) }.isFailure)
            assertEquals(2, imports)
            assertEquals(2, deckImports)
            context.contentResolver.delete(uri, null, null)
            context.contentResolver.delete(imageUri, null, null)
            Unit
        } finally { auth.signOut(); textDb.close(); fileDb.close() }
    }

    @Test fun publishedFileAndDeckAreRestrictedToMembersAndImmutable() = runBlocking {
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val auth = FirebaseEnvironment.auth(context)
        val storage = FirebaseEnvironment.storage(context)
        val db = Room.inMemoryDatabaseBuilder(context, ChatOutboxDatabase::class.java).build()
        val suffix = UUID.randomUUID().toString()
        val password = "Test-$suffix"
        suspend fun register(name: String) = requireNotNull(auth.createUserWithEmailAndPassword("$name-$suffix@example.invalid", password).await().user).uid
        suspend fun login(name: String) { auth.signInWithEmailAndPassword("$name-$suffix@example.invalid", password).await() }
        try {
            val alice = register("alice")
            val bob = register("bob")
            register("outsider")
            login("alice")
            val chat = FirestoreGroupChat(alice, "workspace", auth, FirebaseEnvironment.firestore(context), db.outbox())
            val room = chat.createConversation("Attachments", listOf(bob))
            val messageId = UUID.randomUUID().toString()
            val attachmentId = UUID.randomUUID().toString()
            val bytes = "%PDF-1.7\ntest".toByteArray()
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
            val file = ChatFile(attachmentId, "notes.pdf", ChatFileType.PDF, bytes.size.toLong(), sha)
            val ref = storage.reference.child("studyChatAttachments/$room/$messageId/$attachmentId/$alice")
            val metadata = StorageMetadata.Builder().setContentType(file.type.mime).setCustomMetadata("sha256", sha).build()
            ref.putBytes(bytes, metadata).await()
            login("bob")
            assertTrue("Unpublished file must not be readable by another member", runCatching { ref.getBytes(1024).await() }.isFailure)
            login("alice")
            chat.publishFile(room, messageId, file)
            chat.publishFile(room, messageId, file)
            assertTrue("Published object cannot be overwritten", runCatching { ref.putBytes(bytes, metadata).await() }.isFailure)
            val deck = ChatDeck("Math", "Algebra", listOf(ChatCard("2+2?", "4")))
            val deckId = UUID.randomUUID().toString()
            chat.publishDeck(room, deckId, deck)
            chat.publishDeck(room, deckId, deck)
            login("bob")
            assertTrue(bytes.contentEquals(ref.getBytes(1024).await()))
            val stored = FirebaseEnvironment.firestore(context).collection("studyConversations").document(room)
                .collection("messages").document(deckId).get().await()
            assertEquals("Math", (stored.get("deck") as Map<*, *>)["title"])
            login("outsider")
            assertTrue("Nonmember must not read the file", runCatching { ref.getBytes(1024).await() }.isFailure)
            assertTrue("Nonmember must not read the deck", runCatching {
                FirebaseEnvironment.firestore(context).collection("studyConversations").document(room)
                    .collection("messages").document(deckId).get(com.google.firebase.firestore.Source.SERVER).await()
            }.isFailure)
        } finally { auth.signOut(); db.close() }
    }
}
