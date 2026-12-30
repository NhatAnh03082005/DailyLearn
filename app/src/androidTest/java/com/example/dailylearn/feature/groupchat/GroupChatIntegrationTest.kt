package com.example.dailylearn.feature.groupchat

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.groupchat.data.ChatOutboxDatabase
import com.example.dailylearn.feature.groupchat.data.FirestoreGroupChat
import com.example.dailylearn.feature.groupchat.data.OutgoingText
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.FieldValue
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class GroupChatIntegrationTest {
    @Test fun outboxSurvivesReopeningAndIsIsolatedByUserAndWorkspace() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "chat-test-${UUID.randomUUID()}.db"
        var db = Room.databaseBuilder(context, ChatOutboxDatabase::class.java, name).build()
        try {
            db.outbox().insert(OutgoingText("alice", "one", "id", "room", "pending", 1, ErrorCode.OFFLINE.name))
            db.close()
            db = Room.databaseBuilder(context, ChatOutboxDatabase::class.java, name).build()
            assertEquals("pending", db.outbox().find("alice", "one", "room", "id")?.text)
            assertTrue(db.outbox().all("bob", "one").isEmpty())
            assertTrue(db.outbox().all("alice", "two").isEmpty())
            db.outbox().insert(OutgoingText("alice", "two", "id", "room", "second", 2))
            assertEquals("pending", db.outbox().all("alice", "one").single().text)
            assertEquals("second", db.outbox().all("alice", "two").single().text)
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun membersCanChatUnreadAndRetryWhileOutsiderIsRejected() = runBlocking {
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val auth = FirebaseEnvironment.auth(context)
        val firestore = FirebaseEnvironment.firestore(context)
        val db = Room.inMemoryDatabaseBuilder(context, ChatOutboxDatabase::class.java).build()
        val dao = db.outbox()
        val suffix = UUID.randomUUID().toString()
        val password = "test-$suffix"
        suspend fun register(label: String) = requireNotNull(auth.createUserWithEmailAndPassword("$label-$suffix@example.invalid", password).await().user).uid
        suspend fun login(label: String) { auth.signInWithEmailAndPassword("$label-$suffix@example.invalid", password).await() }
        try {
            val alice = register("alice")
            val bob = register("bob")
            val outsider = register("outsider")
            login("alice")
            val aliceChat = FirestoreGroupChat(alice, "one", auth, firestore, dao)
            assertTrue(runCatching { firestore.collection("studyConversations").document(UUID.randomUUID().toString()).set(
                mapOf("title" to "Invalid counter", "memberIds" to listOf(alice, bob), "createdBy" to alice,
                    "createdAt" to FieldValue.serverTimestamp(), "lastSequence" to 0.0, "lastMessageId" to "")
            ).await() }.isFailure)
            val room = aliceChat.createConversation("Study group", listOf(bob))
            assertEquals(room, aliceChat.createConversation("Study group", listOf(bob), room))
            val roomConflict = runCatching { aliceChat.createConversation("Different title", listOf(bob), room) }.exceptionOrNull()
            assertEquals(ErrorCode.CONFLICT, (roomConflict as? StudyDataException)?.code)
            val group = aliceChat.createConversation("Three people", listOf(bob, outsider))
            val concurrentRoom = aliceChat.createConversation("Concurrent", listOf(bob))
            val secondSender = FirestoreGroupChat(alice, "one", auth, firestore, dao)
            coroutineScope {
                val first = async { aliceChat.enqueue(concurrentRoom, "first") }
                val second = async { secondSender.enqueue(concurrentRoom, "second") }
                first.await()
                second.await()
            }
            val failedConcurrent = dao.all(alice, "one")
            assertTrue("Concurrent outbox errors: ${failedConcurrent.map { it.error }}", failedConcurrent.isEmpty())
            val ordered = withTimeout(15_000) { aliceChat.observeSnapshot(concurrentRoom).first { it.messages.size == 2 } }
            assertEquals(listOf(1L, 2L), ordered.messages.map { it.position.sequence })
            assertTrue(withTimeout(15_000) { aliceChat.observeConversations().first { listing -> listing.rooms.any { it.id == room } } }.rooms.isNotEmpty())
            aliceChat.enqueue(room, "Hello Bob")
            val sent = withTimeout(15_000) { aliceChat.observeSnapshot(room).first { it.messages.isNotEmpty() } }.messages.single()
            assertEquals("Hello Bob", sent.text)
            assertTrue(dao.all(alice, "one").isEmpty())

            // Simulate a process dying after a successful commit but before clearing the outbox.
            dao.insert(OutgoingText(alice, "one", sent.id, room, sent.text, 1))
            aliceChat.retry(room, sent.id)
            assertTrue(dao.all(alice, "one").isEmpty())
            assertEquals(1, firestore.collection("studyConversations").document(room).collection("messages").get(Source.SERVER).await().size())
            dao.insert(OutgoingText(alice, "one", sent.id, room, "Different content", 1))
            aliceChat.retry(room, sent.id)
            assertEquals(ErrorCode.CONFLICT.name, dao.all(alice, "one").single().error)
            dao.delete(alice, "one", sent.id)

            login("bob")
            val bobChat = FirestoreGroupChat(bob, "one", auth, firestore, dao)
            val before = withTimeout(15_000) { bobChat.observeSnapshot(room).first { it.messages.isNotEmpty() } }
            assertEquals(1, before.unreadFor(bob))
            bobChat.markRead(room, before.messages.single().position)
            val after = withTimeout(15_000) { bobChat.observeSnapshot(room).first { it.cursor != null } }
            assertEquals(0, after.unreadFor(bob))
            val bobOtherWorkspace = FirestoreGroupChat(bob, "two", auth, firestore, dao)
            val otherWorkspace = withTimeout(15_000) { bobOtherWorkspace.observeSnapshot(room).first { it.messages.isNotEmpty() } }
            assertEquals(1, otherWorkspace.unreadFor(bob))
            assertTrue(withTimeout(15_000) { bobOtherWorkspace.observeOutbox(room).first() }.isEmpty())
            bobChat.enqueue(room, "Hello Alice")
            val twoMessages = withTimeout(15_000) { bobChat.observeSnapshot(room).first { it.messages.size == 2 } }.messages
            assertEquals(listOf(1L, 2L), twoMessages.map { it.position.sequence })
            bobChat.markRead(room, twoMessages.last().position)
            bobChat.markRead(room, twoMessages.first().position)
            val markerRef = firestore.collection("studyConversations").document(room).collection("readMarkers")
                .document(bob).collection("workspaces").document("one")
            val bobMarker = markerRef.get(Source.SERVER).await()
            assertEquals(2L, bobMarker.getLong("sequence"))
            assertTrue(runCatching { markerRef.set(mapOf("sequence" to 1L, "messageId" to twoMessages.first().id)).await() }.isFailure)
            val messagesRef = firestore.collection("studyConversations").document(room).collection("messages")
            val roomRef = firestore.collection("studyConversations").document(room)
            val forgedId = UUID.randomUUID().toString()
            assertTrue(runCatching { firestore.batch().set(messagesRef.document(forgedId),
                mapOf("senderId" to alice, "text" to "forged", "sentAt" to FieldValue.serverTimestamp(), "sequence" to 3L))
                .update(roomRef, mapOf("lastSequence" to 3L, "lastMessageId" to forgedId)).commit().await() }.isFailure)
            assertTrue(runCatching { roomRef.update("lastSequence", 99L).await() }.isFailure)
            assertTrue(runCatching { messagesRef.document(UUID.randomUUID().toString()).set(
                mapOf("senderId" to bob, "text" to "standalone", "sentAt" to FieldValue.serverTimestamp(), "sequence" to 3L)
            ).await() }.isFailure)
            assertTrue(runCatching { messagesRef.document(sent.id).update("text", "changed").await() }.isFailure)

            firestore.disableNetwork().await()
            val cached = withTimeout(15_000) { bobChat.observeSnapshot(room).first { it.offline } }
            assertEquals(2, cached.messages.size)
            firestore.enableNetwork().await()

            // An old repository must not use its previous account after a switch.
            val stale = runCatching { aliceChat.enqueue(room, "wrong account") }.exceptionOrNull()
            assertEquals(ErrorCode.UNAUTHENTICATED, (stale as? StudyDataException)?.code)
            login("alice")
            assertTrue(runCatching { firestore.collection("studyConversations").document(room)
                .collection("readMarkers").document(bob).collection("workspaces").document("one")
                .get(Source.SERVER).await() }.isFailure)
            login("outsider")
            assertEquals(outsider, auth.currentUser?.uid)
            val outsiderChat = FirestoreGroupChat(outsider, "one", auth, firestore, dao)
            val outsiderRooms = withTimeout(15_000) { outsiderChat.observeConversations().first { it.rooms.any { entry -> entry.id == group } } }
            assertTrue(outsiderRooms.rooms.none { it.id == room })
            assertNotNull(runCatching { withTimeout(15_000) { outsiderChat.observeSnapshot(room).first() } }.exceptionOrNull())
            assertTrue(runCatching { firestore.collection("studyConversations").document(room)
                .collection("messages").get(Source.SERVER).await() }.isFailure)
            assertTrue(runCatching { firestore.collection("studyConversations").document(room)
                .update("memberIds", listOf(alice, bob, outsider)).await() }.isFailure)
            assertFalse(dao.all(outsider, "one").any { it.roomId == room })
            auth.signInAnonymously().await()
            assertTrue(runCatching { firestore.collection("studyConversations").document(group).get(Source.SERVER).await() }.isFailure)
        } finally {
            firestore.enableNetwork().await()
            auth.signOut()
            db.close()
        }
    }

    /** Host must remove and restore adb reverse at the two log markers; see handoff. */
    @Test fun networkDisconnectKeepsTheSameMessageForRetry() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("chatNetworkCut") == "true")
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val auth = FirebaseEnvironment.auth(context)
        val firestore = FirebaseEnvironment.firestore(context)
        val db = Room.inMemoryDatabaseBuilder(context, ChatOutboxDatabase::class.java).build()
        val id = UUID.randomUUID().toString()
        try {
            val uid = requireNotNull(auth.createUserWithEmailAndPassword("offline-$id@example.invalid", "test-$id").await().user).uid
            val chat = FirestoreGroupChat(uid, "one", auth, firestore, db.outbox())
            val room = chat.createConversation("Offline", listOf("partner-$id"))
            val pendingRoom = UUID.randomUUID().toString()
            android.util.Log.i("ChatNetworkTest", "CUT_REVERSE")
            delay(5_000)
            val creationError = runCatching { chat.createConversation("New offline room", listOf("partner-$id"), pendingRoom) }.exceptionOrNull()
            assertTrue((creationError as? StudyDataException)?.code in setOf(ErrorCode.OFFLINE, ErrorCode.UNAVAILABLE))
            withTimeout(20_000) { chat.enqueue(room, "Saved while offline") }
            val pending = db.outbox().all(uid, "one").single()
            assertTrue(pending.error in setOf(ErrorCode.OFFLINE.name, ErrorCode.UNAVAILABLE.name))
            android.util.Log.i("ChatNetworkTest", "RESTORE_REVERSE")
            withTimeout(45_000) {
                var connected = false
                while (!connected) {
                    connected = try {
                        withTimeout(5_000) {
                            firestore.collection("studyConversations").document(room).get(Source.SERVER).await()
                        }
                        true
                    } catch (_: kotlinx.coroutines.TimeoutCancellationException) { false }
                    catch (_: com.google.firebase.firestore.FirebaseFirestoreException) { false }
                    if (!connected) delay(500)
                }
            }
            assertEquals(pendingRoom, chat.createConversation("New offline room", listOf("partner-$id"), pendingRoom))
            chat.retry(room, pending.messageId)
            assertTrue(db.outbox().all(uid, "one").isEmpty())
            val messages = withTimeout(20_000) { chat.observeSnapshot(room).first { it.messages.isNotEmpty() } }.messages
            assertEquals(1, messages.size)
            assertEquals(pending.messageId, messages.single().id)
        } finally {
            auth.signOut()
            db.close()
        }
    }
}
