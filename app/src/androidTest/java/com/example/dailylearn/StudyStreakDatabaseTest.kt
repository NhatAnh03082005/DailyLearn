package com.example.dailylearn

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.feature.streak.PetStage
import com.example.dailylearn.feature.streak.StudyStreakDatabase
import com.example.dailylearn.feature.streak.StudyStreakRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone
import java.util.UUID

class StudyStreakDatabaseTest {
    @Test
    fun deduplicatesSameDayIsolatesProfilesAndRetainsPetStage() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "streak-test-${UUID.randomUUID()}.db"
        fun openDb() = Room.databaseBuilder(context, StudyStreakDatabase::class.java, dbName).build()

        var db = openDb()
        try {
            val repo = StudyStreakRepository(db.studyDays())
            assertTrue(repo.recordLocalDate("user-a", "2026-12-23", "F13"))
            // Duplicate same-day activity (F18) must not create a second row.
            assertFalse(repo.recordLocalDate("user-a", "2026-12-23", "F18"))
            assertTrue(repo.recordLocalDate("user-a", "2026-12-22", "F18"))
            // Simulate UTC+7 midnight boundary events (two same-day events deduplicated in one batch).
            repo.syncFromLearningEvents(
                "user-a",
                listOf(
                    LearningEvent("evt-1", "ws", "F13", "2026-12-20T17:15:00Z", "Đạo hàm"),
                    LearningEvent("evt-1b", "ws", "F18", "2026-12-21T02:00:00Z", "Đạo hàm"),
                ),
                TimeZone.getTimeZone("GMT+07:00"),
            )
            // Non-eligible F09 event must be ignored.
            repo.syncFromLearningEvents(
                "user-a",
                listOf(LearningEvent("evt-2", "ws", "F09", "2026-12-19T10:00:00Z", "Task")),
                TimeZone.getTimeZone("GMT+07:00"),
            )
            db.close()

            db = openDb()
            val reloaded = StudyStreakRepository(db.studyDays())
            assertEquals(3, db.studyDays().countDays("user-a"))
            val statusA = reloaded.observeStatus("user-a") { "2026-12-23" }.first()
            assertEquals(3, statusA.currentStreakDays)
            assertEquals(3, statusA.totalStudyDays)
            assertEquals(PetStage.HATCHLING, statusA.petStage)
            assertTrue(statusA.isLitToday)

            // Missed day later resets streak to 0 while keeping Hatchling pet stage.
            val afterMiss = reloaded.observeStatus("user-a") { "2026-12-25" }.first()
            assertEquals(0, afterMiss.currentStreakDays)
            assertEquals(PetStage.HATCHLING, afterMiss.petStage)
            assertFalse(afterMiss.isLitToday)

            // User B is completely isolated.
            val statusB = reloaded.observeStatus("user-b") { "2026-12-23" }.first()
            assertEquals(0, statusB.totalStudyDays)
            assertEquals(PetStage.EGG, statusB.petStage)
        } finally {
            db.close()
            context.deleteDatabase(dbName)
        }
    }
}
