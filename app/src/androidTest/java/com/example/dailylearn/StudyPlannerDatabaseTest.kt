package com.example.dailylearn

import androidx.room.Room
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
            }
            withDatabase { database ->
                val dao = database.tasks()
                val saved = dao.observeTasks("student", "math").first().single()
                assertEquals(task.copy(id = saved.id, completed = true), saved)
                assertTrue(dao.observeTasks("other-student", "math").first().isEmpty())
                assertTrue(dao.observeTasks("student", "physics").first().isEmpty())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
