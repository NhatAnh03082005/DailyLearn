package com.example.dailylearn

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.data.CombinedLearningEventRepository
import com.example.dailylearn.core.data.LearningEventRepository
import com.example.dailylearn.core.data.local.DailyLearnDatabase
import com.example.dailylearn.core.data.local.LearningEventEntity
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.flashcard.Flashcard
import com.example.dailylearn.feature.flashcard.FlashcardDeck
import com.example.dailylearn.feature.flashcard.ReviewRating
import com.example.dailylearn.feature.flashcard.data.FlashcardRepository
import com.example.dailylearn.feature.planner.PlannerLearningEventRepository
import com.example.dailylearn.feature.planner.StudyPlannerDatabase
import com.example.dailylearn.feature.planner.StudyTask
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CombinedLearningEventTest {
    @Test
    fun plannerAndFlashcardEventsRemainScopedAndDeduplicated() = runBlocking<Unit> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val suffix = UUID.randomUUID().toString()
        val reviewName = "combined-review-$suffix.db"
        val plannerName = "combined-planner-$suffix.db"
        fun openReview() = Room.databaseBuilder(context, DailyLearnDatabase::class.java, reviewName).build()
        fun openPlanner() = Room.databaseBuilder(context, StudyPlannerDatabase::class.java, plannerName)
            .addMigrations(StudyPlannerDatabase.MIGRATION_1_2, StudyPlannerDatabase.MIGRATION_2_3,
                StudyPlannerDatabase.MIGRATION_3_4).build()
        val session = StudySession("student", "Student", "math", "Math")
        var review = openReview()
        var planner = openPlanner()
        try {
            val task = planner.tasks().insert(StudyTask(session.userId, session.workspaceId, "Study limits", 1_800_403_200_000))
            assertEquals(1, planner.tasks().markComplete(task, session.userId, session.workspaceId))
            val plannerEvent = PlannerLearningEventRepository(planner.tasks()).observeEvents(session).first().single()
            val deck = FlashcardDeck(session.userId, session.workspaceId, "deck", "Derivatives")
            val card = Flashcard("card", "What is a derivative?", "A rate of change")
            val repository = FlashcardRepository(review)
            repository.initializeDeck(deck, listOf(card))
            repository.recordReview(deck, card.cardId, "review-id", ReviewRating.GOOD, 1_700_000_000_000)
            repository.recordReview(deck, card.cardId, "review-id", ReviewRating.GOOD, 1_700_000_000_000)
            review.learningEventDao().insert(LearningEventEntity(
                plannerEvent.eventId, session.userId, session.workspaceId, plannerEvent.featureId,
                plannerEvent.occurredAt, plannerEvent.topic,
            ))
            review.close()
            planner.close()
            review = openReview()
            planner = openPlanner()
            val combined = CombinedLearningEventRepository(
                LearningEventRepository(review.learningEventDao()), PlannerLearningEventRepository(planner.tasks())
            )
            val events = combined.observeEvents(session).first()
            assertEquals(listOf("F13", "F09"), events.map { it.featureId })
            assertEquals(setOf("review-id", plannerEvent.eventId), events.map { it.eventId }.toSet())
            assertTrue(combined.observeEvents(session.copy(userId = "other")).first().isEmpty())
            assertTrue(combined.observeEvents(session.copy(workspaceId = "other")).first().isEmpty())
        } finally {
            review.close()
            planner.close()
            context.deleteDatabase(reviewName)
            context.deleteDatabase(plannerName)
        }
    }
}
