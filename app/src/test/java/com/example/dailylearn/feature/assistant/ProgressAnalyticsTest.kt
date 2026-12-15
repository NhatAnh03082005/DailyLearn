package com.example.dailylearn.feature.assistant

import com.example.dailylearn.core.model.LearningEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressAnalyticsTest {
    private val now = ProgressAnalytics.parseUtcMillis("2026-12-13T12:00:00.000Z")!!

    @Test
    fun deduplicatesEventsAndCountsByFeatureAndPeriod() {
        val events = listOf(
            LearningEvent("evt-1", "demo-math", "F13", "2026-12-13T09:00:00Z", "Đạo hàm"),
            LearningEvent("evt-1", "demo-math", "F13", "2026-12-13T09:00:00Z", "Đạo hàm"),
            LearningEvent("evt-2", "demo-math", "F18", "2026-12-12T10:00:00Z", "Đạo hàm"),
            LearningEvent("evt-3", "demo-math", "F09", "2026-12-11T08:00:00Z", "Quy tắc lũy thừa"),
            LearningEvent("evt-4", "demo-math", "F21", "2026-12-01T08:00:00Z", "Giới hạn"),
            LearningEvent("evt-5", "demo-math", "F20", "2026-10-15T08:00:00Z", "Tích phân"),
        )

        val week = ProgressAnalytics.aggregateProgress(events, weeklyTarget = 4, ProgressPeriod.WEEK, now)
        assertEquals(1, week.flashcardsReviewed)
        assertEquals(1, week.quizzesSubmitted)
        assertEquals(1, week.tasksCompleted)
        assertEquals(0, week.tutorChats)
        assertEquals(0, week.problemsSolved)
        assertEquals(3, week.totalEvents)
        assertEquals(3, week.streakDays)
        assertEquals(3, week.goalCompleted)
        assertEquals(75, week.goalPercent)
        assertEquals(ProgressRecommendation.USE_AI_TUTOR, week.recommendation)

        val month = ProgressAnalytics.aggregateProgress(events, weeklyTarget = 2, ProgressPeriod.MONTH, now)
        assertEquals(4, month.totalEvents)
        assertEquals(100, month.goalPercent)
        assertEquals(ProgressRecommendation.KEEP_STREAK, month.recommendation)

        val all = ProgressAnalytics.aggregateProgress(events, weeklyTarget = 5, ProgressPeriod.ALL, now)
        assertEquals(5, all.totalEvents)
        assertEquals(1, all.problemsSolved)
        assertEquals("Đạo hàm", all.topics.first().topic)
        assertEquals(2, all.topics.first().count)
    }

    @Test
    fun emptyEventsRecommendStartingLearning() {
        val empty = ProgressAnalytics.aggregateProgress(emptyList(), weeklyTarget = 5, ProgressPeriod.ALL, now)
        assertEquals(0, empty.totalEvents)
        assertEquals(0, empty.streakDays)
        assertEquals(0, empty.goalPercent)
        assertEquals(ProgressRecommendation.START_LEARNING, empty.recommendation)
    }
}
