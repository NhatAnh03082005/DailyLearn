package com.example.dailylearn.di

import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.domain.repository.RecordResult
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.flashcard.ReviewRating
import com.example.dailylearn.feature.flashcard.data.FlashcardPdfExporter
import com.example.dailylearn.feature.flashcard.data.LocalDeckStore
import com.example.dailylearn.feature.flashcard.data.deckStore
import com.example.dailylearn.feature.flashcard.data.local.DeckDatabase
import com.example.dailylearn.feature.journey.data.RoomStudyActivityRecorder
import com.example.dailylearn.feature.journey.data.RoomStudyJourney
import com.example.dailylearn.feature.journey.data.StudyJourneyDatabase
import com.example.dailylearn.feature.practice.data.AttemptDatabase
import com.example.dailylearn.feature.practice.data.RoomAttemptStore
import com.example.dailylearn.feature.practice.data.attemptStore
import com.example.dailylearn.feature.practice.domain.Attempt
import com.example.dailylearn.feature.practice.domain.sampleExam
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeCompletionIntegrationTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun reviewAndCrossWorkspaceQuizRecordTwoActivitiesOnOneCalendarDay() = runBlocking {
        val deckDb = Room.inMemoryDatabaseBuilder(context, DeckDatabase::class.java).build()
        val attemptDb = Room.inMemoryDatabaseBuilder(context, AttemptDatabase::class.java).build()
        val journeyDb = Room.inMemoryDatabaseBuilder(context, StudyJourneyDatabase::class.java).build()
        try {
            val fixedNow = requireNotNull(
                SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
                    .apply { timeZone = TimeZone.getTimeZone("UTC") }
                    .parse("2026-12-28T05:00:00.000Z"),
            ).time
            val decks = LocalDeckStore(deckDb, FlashcardPdfExporter(context.contentResolver), now = { fixedNow })
            val attempts = RoomAttemptStore(attemptDb.attempts())
            val ownerId = "learner-c5"
            val ws1 = StudySession(ownerId, "", "ws-1", "")
            val ws2 = StudySession(ownerId, "", "ws-2", "")
            val active = MutableStateFlow<String?>(ownerId)
            val recorder = RoomStudyActivityRecorder(journeyDb.journey()) { active.value }
            val journey = RoomStudyJourney(journeyDb.journey(), ownerId, active)

            val deckId = decks.saveDeck(ws1, null, "Giải tích", "Đạo hàm")
            decks.saveCard(ws1, deckId, null, "d/dx (x^2)", "2x")
            decks.startReview(ws1, deckId)
            val review = requireNotNull(decks.decks(ws1).single().review)
            decks.rate(ws1, deckId, review, ReviewRating.GOOD)
            val pendingReview = decks.pendingReviews(ws1).first().single()

            val reviewJob = launch { deliverPracticeCompletions(ws1, decks, attempts) { recorder.record(it) } }
            withTimeout(15_000) { decks.pendingReviews(ws1).first { it.isEmpty() } }
            reviewJob.cancelAndJoin()

            val day = journey.observeDates().first().single()
            val afterReview = journey.observeActivities(day).first()
            assertEquals(1, afterReview.size)
            assertEquals("FLASHCARD_REVIEW", afterReview.single().activityType)
            assertEquals("Đạo hàm", afterReview.single().topic)

            assertEquals(RecordResult.DUPLICATE, recorder.record(pendingReview.event(ws1)))
            assertEquals(listOf(day), journey.observeDates().first())
            assertEquals(1, journey.observeActivities(day).first().size)

            val quiz = sampleExam.copy(id = "quiz-ws2", title = "Quiz Đạo hàm", deckId = "deck-ws2")
            val attempt = Attempt("attempt-ws2", quiz, fixedNow - 1_000)
                .let { it.answer(it.current.correctOptionId) }
                .submit(fixedNow, pendingReview.timeZoneId)
            attempts.save(ws2, attempt)

            val quizJob = launch { deliverPracticeCompletions(ws2, decks, attempts) { recorder.record(it) } }
            withTimeout(15_000) { attempts.pending(ws2).first { it.isEmpty() } }
            quizJob.cancelAndJoin()

            assertEquals(listOf(day), journey.observeDates().first())
            val activities = journey.observeActivities(day).first()
            assertEquals(2, activities.size)
            assertEquals(setOf("FLASHCARD_REVIEW", "QUIZ_SUBMISSION"), activities.map { it.activityType }.toSet())
            assertEquals(setOf("Đạo hàm", "Quiz Đạo hàm"), activities.map { it.topic }.toSet())
        } finally {
            deckDb.close()
            attemptDb.close()
            journeyDb.close()
        }
    }

    @Test fun profileSwitchKeepsPendingEventsForOriginalOwner() = runBlocking {
        val decks = deckStore(context)
        val attempts = attemptStore(context)
        val journeyDao = StudyJourneyDatabase.get(context).journey()
        val guest = StudySession("guest-${UUID.randomUUID()}", "", "offline", "")
        val signedInId = "user-${UUID.randomUUID()}"

        val deckId = decks.saveDeck(guest, null, "Ôn nhanh", "Giới hạn")
        decks.saveCard(guest, deckId, null, "lim sin(x)/x", "1")
        decks.startReview(guest, deckId)
        val review = requireNotNull(decks.decks(guest).single { it.id == deckId }.review)
        decks.rate(guest, deckId, review, ReviewRating.GOOD)
        val completion = decks.pendingReviews(guest).first().single()
        val examAttempt = Attempt("exam-${UUID.randomUUID()}", sampleExam, completion.completedAtMillis - 1_000)
            .let { it.answer(it.current.correctOptionId) }
            .submit(completion.completedAtMillis, completion.timeZoneId)
        attempts.save(guest, examAttempt)

        var checks = 0
        withTimeout(15_000) {
            recordPractice(context, guest, decks) { if (checks++ == 0) guest.userId else signedInId }
        }
        assertTrue(journeyDao.observeDates(signedInId).first().isEmpty())
        assertTrue(journeyDao.observeDates(guest.userId).first().isEmpty())
        assertEquals(1, decks.pendingReviews(guest).first().size)
        assertEquals(1, attempts.pending(guest).first().size)

        val delivery = launch { recordPractice(context, guest, decks) { guest.userId } }
        withTimeout(15_000) {
            decks.pendingReviews(guest).first { it.isEmpty() }
            attempts.pending(guest).first { it.isEmpty() }
        }
        delivery.cancelAndJoin()

        assertTrue(journeyDao.observeDates(signedInId).first().isEmpty())
        val day = journeyDao.observeDates(guest.userId).first().single()
        val activities = journeyDao.observeActivities(guest.userId, day).first()
        assertEquals(setOf("FLASHCARD_REVIEW", "EXAM_SUBMISSION"), activities.map { it.activityType }.toSet())
    }

    @Test fun transientFailureRetriesWithSameEventIdWithoutDuplicates() = runBlocking {
        val deckDb = Room.inMemoryDatabaseBuilder(context, DeckDatabase::class.java).build()
        val attemptDb = Room.inMemoryDatabaseBuilder(context, AttemptDatabase::class.java).build()
        val journeyDb = Room.inMemoryDatabaseBuilder(context, StudyJourneyDatabase::class.java).build()
        try {
            val decks = LocalDeckStore(deckDb, FlashcardPdfExporter(context.contentResolver))
            val attempts = RoomAttemptStore(attemptDb.attempts())
            val owner = StudySession("retry-owner", "", "ws-1", "")
            val active = MutableStateFlow<String?>(owner.userId)
            val recorder = RoomStudyActivityRecorder(journeyDb.journey()) { active.value }
            val journey = RoomStudyJourney(journeyDb.journey(), owner.userId, active)

            val deckId = decks.saveDeck(owner, null, "Chuỗi số", "Chuỗi hội tụ")
            decks.saveCard(owner, deckId, null, "1/2 + 1/4 + ...", "1")
            decks.startReview(owner, deckId)
            val review = requireNotNull(decks.decks(owner).single().review)
            decks.rate(owner, deckId, review, ReviewRating.GOOD)

            val seenIds = mutableListOf<String>()
            val results = mutableListOf<RecordResult>()

            val firstError = runCatching {
                deliverPracticeCompletions(owner, decks, attempts) { event ->
                    seenIds += event.eventId
                    throw SQLiteException("transient write failure before persist")
                }
            }.exceptionOrNull()
            assertTrue(firstError is SQLiteException)
            assertEquals(1, decks.pendingReviews(owner).first().size)
            assertTrue(journey.observeDates().first().isEmpty())

            val secondError = runCatching {
                deliverPracticeCompletions(owner, decks, attempts) { event ->
                    seenIds += event.eventId
                    results += recorder.record(event)
                    throw SQLiteException("simulated interruption before ack")
                }
            }.exceptionOrNull()
            assertTrue(secondError is SQLiteException)
            assertEquals(1, decks.pendingReviews(owner).first().size)
            assertEquals(1, journey.observeDates().first().size)

            val recovery = launch {
                deliverPracticeCompletions(owner, decks, attempts) { event ->
                    seenIds += event.eventId
                    results += recorder.record(event)
                }
            }
            withTimeout(15_000) { decks.pendingReviews(owner).first { it.isEmpty() } }
            recovery.cancelAndJoin()

            assertEquals(3, seenIds.size)
            assertEquals(1, seenIds.distinct().size)
            assertEquals(listOf(RecordResult.RECORDED, RecordResult.DUPLICATE), results)
            val day = journey.observeDates().first().single()
            assertEquals(1, journey.observeActivities(day).first().size)
        } finally {
            deckDb.close()
            attemptDb.close()
            journeyDb.close()
        }
    }
}
