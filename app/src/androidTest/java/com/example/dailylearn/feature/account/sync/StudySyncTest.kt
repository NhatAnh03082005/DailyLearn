package com.example.dailylearn.feature.account.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.data.sync.LocalStudySync
import com.example.dailylearn.core.data.sync.RoomSyncStateStore
import com.example.dailylearn.core.data.sync.SyncDatabase
import com.example.dailylearn.core.data.sync.SyncEngine
import com.example.dailylearn.core.data.sync.SyncRemote
import com.example.dailylearn.core.data.sync.SyncScope
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.data.FirestorePaths
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.account.sync.data.FirestoreSyncRemote
import com.example.dailylearn.feature.flashcard.data.DeckSync
import com.example.dailylearn.feature.flashcard.data.FlashcardPdfExporter
import com.example.dailylearn.feature.flashcard.data.LocalDeckStore
import com.example.dailylearn.feature.flashcard.data.local.DeckDatabase
import com.example.dailylearn.feature.journey.data.ActivitySync
import com.example.dailylearn.feature.journey.data.RecordedActivity
import com.example.dailylearn.feature.journey.data.StudyJourneyDatabase
import com.example.dailylearn.feature.practice.data.AttemptDatabase
import com.example.dailylearn.feature.practice.data.AttemptSync
import com.example.dailylearn.feature.practice.data.RoomAttemptStore
import com.example.dailylearn.feature.practice.domain.Attempt
import com.example.dailylearn.feature.practice.domain.Choice
import com.example.dailylearn.feature.practice.domain.Exam
import com.example.dailylearn.feature.practice.domain.ExamQuestion
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** F-TK04: two devices with separate databases share one account through the Firestore emulator. */
class StudySyncTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val devices = mutableListOf<Device>()

    private inner class Device(val session: StudySession, remote: SyncRemote) {
        val deckDb = Room.inMemoryDatabaseBuilder(context, DeckDatabase::class.java).build()
        val attemptDb = Room.inMemoryDatabaseBuilder(context, AttemptDatabase::class.java).build()
        val journeyDb = Room.inMemoryDatabaseBuilder(context, StudyJourneyDatabase::class.java).build()
        val syncDb = Room.inMemoryDatabaseBuilder(context, SyncDatabase::class.java).build()
        val decks = LocalDeckStore(deckDb, FlashcardPdfExporter(context.contentResolver)) { 1_000L }
        val attempts = RoomAttemptStore(attemptDb.attempts())
        val deckSync = DeckSync(deckDb)
        private val participants =
            listOf(deckSync, AttemptSync(attemptDb.attempts()), ActivitySync(journeyDb.journey()))
        val sync = LocalStudySync(participants, SyncEngine(participants, remote,
            RoomSyncStateStore(syncDb.sync())) { }, syncDb.sync(), schedule = { })

        init { devices += this }
        fun run() = runBlocking { sync.run(session) }
        suspend fun summary() = withTimeout(10_000) { sync.observe(session).first() }
        fun close() = listOf(deckDb, attemptDb, journeyDb, syncDb).forEach { it.close() }
    }

    @After fun close() = devices.forEach { it.close() }

    private suspend fun account(): Pair<StudySession, FirebaseFirestore> {
        assumeTrue(BuildConfig.FIREBASE_AUTH && FirebaseEnvironment.usesEmulator)
        val auth = FirebaseEnvironment.auth(context)
        val id = UUID.randomUUID().toString()
        val user = withTimeout(30_000) { auth.createUserWithEmailAndPassword("$id@example.invalid", id).await().user }
        return StudySession(requireNotNull(user).uid, "", "math", "") to FirebaseEnvironment.firestore(context)
    }

    @Test fun twoDevicesConvergeAndKeepBothVersionsOfAConflict() = runBlocking<Unit> {
        val (session, firestore) = account()
        val remote = FirestoreSyncRemote(firestore, FirestorePaths(firestore))
        val phone = Device(session, remote)
        val tablet = Device(session, remote)

        val deckId = phone.decks.saveDeck(session, null, "Calculus", "Math")
        phone.decks.saveCard(session, deckId, null, "Question", "Answer")
        phone.attempts.save(session, attempt("result"))
        phone.attempts.save(session, attempt("draft").copy(submittedAtMillis = null, timeZoneId = null))
        phone.journeyDb.journey().record(activity(session.userId, "event-1")) { }
        assertEquals(3, phone.summary().pendingCount)
        phone.run()
        assertEquals(0, phone.summary().pendingCount)
        tablet.run()

        val card = tablet.decks.decks(session).single().cards.single()
        assertEquals("Question", card.question)
        assertEquals(listOf("result"), tablet.attempts.history(session).map { it.id })
        assertTrue(tablet.attempts.pending(session).first().isEmpty())
        assertEquals(listOf("event-1"), tablet.journeyDb.journey().activities(session.userId).map { it.eventId })

        phone.decks.saveCard(session, deckId, card.id, "Question", "From phone")
        tablet.decks.saveCard(session, deckId, card.id, "Question", "From tablet")
        phone.run(); tablet.run(); phone.run()
        fun answers(device: Device) = runBlocking { device.decks.decks(session).single().cards.map { it.answer } }
        assertEquals(listOf("From tablet", "From phone"), answers(tablet))
        assertEquals(answers(tablet), answers(phone))
        val conflict = tablet.summary().conflicts.single()
        assertTrue(phone.summary().conflicts.isEmpty())

        tablet.sync.resolve(session, conflict.conflictId, conflict.remote.itemId)
        assertTrue(tablet.summary().conflicts.isEmpty())
        tablet.run(); phone.run()
        assertEquals(listOf("From phone"), answers(phone))

        phone.decks.remove(session, deckId)
        phone.run(); tablet.run()
        assertTrue(tablet.deckDb.dao().decks(session.userId, session.workspaceId).isEmpty())
    }

    @Test fun anotherAccountCannotReadOrWriteTheRecords() = runBlocking<Unit> {
        val (owner, firestore) = account()
        val remote = FirestoreSyncRemote(firestore, FirestorePaths(firestore))
        val scope = SyncScope(owner.userId, owner.workspaceId, "flashcard-deck")
        assertEquals(null, remote.push(scope, "deck", 0, "{}"))
        assertEquals("{}", remote.changesSince(scope, 0).records.single().payload)
        assertEquals(1L, remote.push(scope, "deck", 0, "stale")?.revision)
        account()
        listOf<suspend () -> Any?>({ remote.changesSince(scope, 0) }, { remote.push(scope, "deck", 1, "{}") }).forEach {
            val failure = assertThrows(StudyDataException::class.java) { runBlocking { it() } }
            assertEquals(ErrorCode.FORBIDDEN, failure.code)
        }
    }

    @Test fun applyingARemoteDeckKeepsTheReviewAndRejectsStaleWrites() = runBlocking<Unit> {
        val session = StudySession("local", "", "math", "")
        val device = Device(session, object : SyncRemote {
            override suspend fun changesSince(scope: SyncScope, cursor: Long) = error("unused")
            override suspend fun push(scope: SyncScope, entityId: String, revision: Long, payload: String?) = error("unused")
        })
        val deck = device.decks.decks(session).single()
        assertEquals("sample-times-7", deck.id)
        assertTrue(device.deckSync.snapshot(session).isEmpty())
        device.decks.saveCard(session, deck.id, deck.cards.first().id, "First", "Answer")
        val payload = device.deckSync.snapshot(session).getValue(deck.id)
        device.decks.saveCard(session, deck.id, deck.cards.first().id, "Edited", "Answer")
        assertFalse(device.deckSync.apply(session, deck.id, payload, null))
        assertEquals("Edited", device.decks.decks(session).single().cards.first().question)
        val edited = device.deckSync.snapshot(session).getValue(deck.id)
        assertTrue(device.deckSync.apply(session, deck.id, edited, payload))
        assertEquals(payload, device.deckSync.snapshot(session).getValue(deck.id))
        assertTrue(device.deckSync.snapshot(session.copy(workspaceId = "other")).isEmpty())
    }

    private fun attempt(id: String) = Attempt(
        id, Exam("exam", 1, "Exam", questions = listOf(ExamQuestion("q", "1 + 1", listOf(Choice("a", "1"),
            Choice("b", "2"), Choice("c", "3"), Choice("d", "4")), "b", "Sum", emptyList(), null)), ai = false, deckId = null),
        startedAtMillis = 1, answers = mapOf("q" to "a"), submittedAtMillis = 2, timeZoneId = "Asia/Ho_Chi_Minh",
    )

    private fun activity(userId: String, id: String) = RecordedActivity(userId, id, "math", "session", "QUIZ",
        "2026-12-30", "Asia/Ho_Chi_Minh", "2026-12-30T01:00:00Z", "Math")
}
