package com.example.dailylearn

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.planner.PlannerLearningEventRepository
import com.example.dailylearn.feature.planner.StudyPlannerDatabase
import com.example.dailylearn.feature.planner.StudyTask
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerLearningEventTest {
    @Test
    fun f09EventsUseSharedFormatAndRemainScopedAfterRestart() = runBlocking<Unit> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "planner-events-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, StudyPlannerDatabase::class.java, databaseName)
            .addMigrations(
                StudyPlannerDatabase.MIGRATION_1_2,
                StudyPlannerDatabase.MIGRATION_2_3,
                StudyPlannerDatabase.MIGRATION_3_4,
            ).build()
        val session = StudySession("student", "Student", "math", "Math")
        val otherUser = session.copy(userId = "other")
        val otherWorkspace = session.copy(workspaceId = "physics")
        try {
            val first = open()
            val eventId: String
            try {
                val dao = first.tasks()
                val task = dao.insert(StudyTask(session.userId, session.workspaceId, "Review limits", 1_800_403_200_000))
                assertEquals(1, dao.markComplete(task, session.userId, session.workspaceId))
                assertEquals(0, dao.markComplete(task, session.userId, session.workspaceId))
                val source = PlannerLearningEventRepository(dao)
                val event = source.observeEvents(session).first().single()
                assertEquals("F09", event.featureId)
                assertEquals("math", event.workspaceId)
                assertEquals("Review limits", event.topic)
                assertTrue(event.occurredAt.endsWith("Z"))
                assertTrue(source.observeEvents(otherUser).first().isEmpty())
                assertTrue(source.observeEvents(otherWorkspace).first().isEmpty())
                eventId = event.eventId
            } finally { first.close() }

            val reopened = open()
            try {
                val events = PlannerLearningEventRepository(reopened.tasks()).observeEvents(session).first()
                assertEquals(1, events.size)
                assertEquals(eventId, events.single().eventId)
            } finally { reopened.close() }
        } finally { context.deleteDatabase(databaseName) }
    }
}
