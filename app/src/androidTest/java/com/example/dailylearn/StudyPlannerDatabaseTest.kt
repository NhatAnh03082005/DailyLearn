package com.example.dailylearn

import androidx.room.Room
import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.feature.planner.StudyPlannerDatabase
import com.example.dailylearn.feature.planner.StudyTask
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

class StudyPlannerDatabaseTest {
    @Test
    fun completedTaskAndDateSurviveReopeningTheDatabase() = runBlocking<Unit> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "study-planner-test-${UUID.randomUUID()}.db"
        suspend fun withDatabase(block: suspend (StudyPlannerDatabase) -> Unit) {
            val database = Room.databaseBuilder(context, StudyPlannerDatabase::class.java, name).build()
            try {
                block(database)
            } finally {
                database.close()
            }
        }

        try {
            val task = StudyTask("student", "math", "Review derivatives", 1_800_403_200_000)
            withDatabase { database ->
                val dao = database.tasks()
                val id = dao.insert(task)
                assertFalse(dao.observeTasks("student", "math").first().single().completed)
                assertEquals(0, dao.markComplete(id, "other-student", "math"))
                assertEquals(0, dao.markComplete(id, "student", "physics"))
                assertEquals(1, dao.markComplete(id, "student", "math"))
                assertEquals(0, dao.markComplete(id, "student", "math"))
                val event = dao.observeEvents("student", "math").first().single()
                assertEquals("F09", event.featureId)
                assertEquals(task.title, event.topic)
                assertEquals(id, event.taskId)
                assertTrue(event.occurredAt.endsWith("Z"))
                assertTrue(dao.observeEvents("other-student", "math").first().isEmpty())
            }
            withDatabase { database ->
                val dao = database.tasks()
                val saved = dao.observeTasks("student", "math").first().single()
                assertEquals(task.copy(id = saved.id, completed = true), saved)
                assertTrue(dao.observeTasks("other-student", "math").first().isEmpty())
                assertTrue(dao.observeTasks("student", "physics").first().isEmpty())
                val event = dao.observeEvents("student", "math").first().single()
                assertEquals(saved.id, event.taskId)
                assertEquals(0, dao.markComplete(saved.id, "student", "math"))
                assertEquals(event, dao.observeEvents("student", "math").first().single())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migrationPreservesOldTasksAndConcurrentCompletionRecordsOneEvent() = runBlocking<Unit> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "study-planner-migration-${UUID.randomUUID()}.db"
        val path = context.getDatabasePath(name)
        path.parentFile?.mkdirs()
        try {
            SQLiteDatabase.openOrCreateDatabase(path, null).use { database ->
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS study_tasks (
                        userId TEXT NOT NULL, workspaceId TEXT NOT NULL, title TEXT NOT NULL,
                        scheduledDateUtcMillis INTEGER NOT NULL, completed INTEGER NOT NULL,
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL
                    )
                """.trimIndent())
                database.execSQL("CREATE INDEX IF NOT EXISTS index_study_tasks_userId_workspaceId ON study_tasks (userId, workspaceId)")
                database.execSQL("INSERT INTO study_tasks (userId, workspaceId, title, scheduledDateUtcMillis, completed) VALUES ('student', 'math', 'Legacy task', 1800403200000, 0)")
                database.version = 1
            }
            val database = Room.databaseBuilder(context, StudyPlannerDatabase::class.java, name)
                .addMigrations(
                    StudyPlannerDatabase.MIGRATION_1_2,
                    StudyPlannerDatabase.MIGRATION_2_3,
                    StudyPlannerDatabase.MIGRATION_3_4,
                ).build()
            try {
                val dao = database.tasks()
                val task = dao.observeTasks("student", "math").first().single()
                assertEquals("Legacy task", task.title)
                assertEquals(1, task.priority)
                assertEquals(30, task.durationMinutes)
                assertEquals(null, task.deadlineUtcMillis)
                assertFalse(task.reminderEnabled)
                val dated = dao.insert(StudyTask(
                    "student", "math", "Deadline task", 100, priority = 2,
                    durationMinutes = 45, deadlineUtcMillis = 200,
                ))
                assertEquals(0, dao.reschedule(dated, "student", "math", 201))
                assertEquals(0, dao.reschedule(dated, "student", "physics", 150))
                assertEquals(1, dao.reschedule(dated, "student", "math", 150))
                val saved = dao.observeTasks("student", "math").first().first { it.id == dated }
                assertEquals(150, saved.scheduledDateUtcMillis)
                assertEquals(2, saved.priority)
                assertEquals(45, saved.durationMinutes)
                val outcomes = coroutineScope {
                    (1..2).map { async { dao.markComplete(task.id, "student", "math") } }.awaitAll()
                }
                assertEquals(listOf(0, 1), outcomes.sorted())
                assertEquals(task.id, dao.observeEvents("student", "math").first().single().taskId)
                assertTrue(dao.observeTasks("student", "math").first().first { it.id == task.id }.completed)
            } finally {
                database.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
