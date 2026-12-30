package com.example.dailylearn.feature.journey

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.ActivityType
import com.example.dailylearn.core.domain.repository.RecordResult
import com.example.dailylearn.core.domain.repository.StudyCompletionEvent
import com.example.dailylearn.feature.journey.data.RoomStudyActivityRecorder
import com.example.dailylearn.feature.journey.data.RoomStudyJourney
import com.example.dailylearn.feature.journey.data.RecordedActivity
import com.example.dailylearn.feature.journey.data.StudyJourneyDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.async
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class StudyJourneyDatabaseTest {
    @Test fun rollsBackIfProfileChangesDuringTransaction() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StudyJourneyDatabase::class.java).build()
        try {
            val row = RecordedActivity("user", "event", "workspace", "session", "FLASHCARD_REVIEW",
                "2027-01-01", "Asia/Ho_Chi_Minh", "2026-12-31T17:30:00.000Z", "Math")
            var checks = 0
            val failure = runCatching {
                db.journey().record(row) {
                    checks++
                    if (checks == 2) throw StudyDataException(ErrorCode.FORBIDDEN)
                }
            }.exceptionOrNull()
            assertTrue(failure is StudyDataException && failure.code == ErrorCode.FORBIDDEN)
            assertTrue(db.journey().observeDates("user").first().isEmpty())
            assertTrue(db.journey().observeActivities("user", "2027-01-01").first().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test fun persistedActivitySurvivesDatabaseReopen() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "journey-test-${UUID.randomUUID()}.db"
        val event = StudyCompletionEvent("persisted", "user", "workspace", ActivityType.EXAM_SUBMISSION,
            "attempt", "2026-12-31T17:30:00.000Z", "2027-01-01", "Asia/Ho_Chi_Minh", "Math",
            answeredQuestionCount = 1)
        try {
            var db = Room.databaseBuilder(context, StudyJourneyDatabase::class.java, name).build()
            RoomStudyActivityRecorder(db.journey()) { "user" }.record(event)
            db.close()
            db = Room.databaseBuilder(context, StudyJourneyDatabase::class.java, name).build()
            try {
                assertEquals(listOf("2027-01-01"), db.journey().observeDates("user").first())
                assertEquals(RecordResult.DUPLICATE, RoomStudyActivityRecorder(db.journey()) { "user" }.record(event))
            } finally {
                db.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun retriesAndMultipleWorkspacesRecordOneDayPerProfile() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StudyJourneyDatabase::class.java).build()
        try {
            var active = "user"
            val recorder = RoomStudyActivityRecorder(db.journey()) { active }
            val event = StudyCompletionEvent("event1", "user", "workspace1", ActivityType.FLASHCARD_REVIEW,
                "session1", "2026-12-31T17:30:00.000Z", "2027-01-01", "Asia/Ho_Chi_Minh", "Math", 1)
            assertEquals(RecordResult.RECORDED, recorder.record(event))
            assertEquals(RecordResult.DUPLICATE, recorder.record(event))
            assertEquals(RecordResult.RECORDED, recorder.record(event.copy(eventId = "event2", workspaceId = "workspace2")))
            assertEquals(listOf("2027-01-01"), db.journey().observeDates("user").first())
            assertEquals(2, db.journey().observeActivities("user", "2027-01-01").first().size)
            val profile = MutableStateFlow<String?>("user")
            val journey = RoomStudyJourney(db.journey(), "user", profile)
            assertEquals(listOf("2027-01-01"), journey.observeDates().first())
            val started = CompletableDeferred<Unit>()
            val ongoing = async {
                runCatching { journey.observeDates().onEach { started.complete(Unit) }.drop(1).first() }.exceptionOrNull()
            }
            started.await()
            profile.value = "other"
            val ongoingFailure = ongoing.await()
            assertTrue(ongoingFailure is StudyDataException && ongoingFailure.code == ErrorCode.FORBIDDEN)
            val readFailure = runCatching { journey.observeDates().first() }.exceptionOrNull()
            assertTrue(readFailure is StudyDataException && readFailure.code == ErrorCode.FORBIDDEN)
            active = "other"
            val failure = runCatching { recorder.record(event) }.exceptionOrNull()
            assertTrue(failure is StudyDataException && failure.code == ErrorCode.FORBIDDEN)
            assertTrue(db.journey().observeDates("other").first().isEmpty())
        } finally {
            db.close()
        }
    }
}
