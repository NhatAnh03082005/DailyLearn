package com.example.dailylearn.feature.assistant

import com.example.dailylearn.core.model.LearningEvent
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal object ProgressAnalytics {
    private const val MILLIS_PER_DAY = 86_400_000L
    const val DEFAULT_WEEKLY_TARGET = 5

    fun parseUtcMillis(isoTimestamp: String): Long? {
        val trimmed = isoTimestamp.trim()
        val patterns = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
        )
        for (pattern in patterns) {
            val format = SimpleDateFormat(pattern, Locale.ROOT).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }
            try {
                return format.parse(trimmed)?.time
            } catch (_: ParseException) {
                // Try next supported UTC ISO-8601 format.
            }
        }
        return null
    }

    fun aggregateProgress(
        events: List<LearningEvent>,
        weeklyTarget: Int,
        period: ProgressPeriod,
        nowMillis: Long,
    ): ProgressSummary {
        val safeTarget = weeklyTarget.coerceIn(1, 500)
        val deduplicated = events.distinctBy(LearningEvent::eventId)
        val parsedPairs = deduplicated.map { event -> event to parseUtcMillis(event.occurredAt) }

        val cutoffMillis = period.days?.let { days -> nowMillis - days * MILLIS_PER_DAY }
        val filtered = parsedPairs.filter { (_, millis) ->
            cutoffMillis == null || (millis != null && millis >= cutoffMillis)
        }.map { it.first }

        var flashcardsReviewed = 0
        var quizzesSubmitted = 0
        var tasksCompleted = 0
        var problemsSolved = 0
        var tutorChats = 0
        val topicCounts = linkedMapOf<String, Int>()

        for (event in filtered) {
            when (event.featureId) {
                "F13" -> flashcardsReviewed++
                "F18" -> quizzesSubmitted++
                "F09" -> tasksCompleted++
                "F20" -> problemsSolved++
                "F21" -> tutorChats++
            }
            val topic = event.topic.trim()
            if (topic.isNotEmpty()) {
                topicCounts[topic] = (topicCounts[topic] ?: 0) + 1
            }
        }

        val weekCutoff = nowMillis - 7L * MILLIS_PER_DAY
        val goalCompleted = parsedPairs.count { (_, millis) -> millis != null && millis >= weekCutoff }
        val goalPercent = ((goalCompleted * 100) / safeTarget).coerceIn(0, 100)

        val streakDays = computeStreakDays(parsedPairs.mapNotNull { it.second }, nowMillis)

        val topics = topicCounts.entries
            .map { (topic, count) -> TopicProgress(topic, count) }
            .sortedWith(compareByDescending<TopicProgress> { it.count }.thenBy { it.topic })

        val recommendation = pickRecommendation(
            totalEvents = filtered.size,
            flashcardsReviewed = flashcardsReviewed,
            quizzesSubmitted = quizzesSubmitted,
            tasksCompleted = tasksCompleted,
            tutorChats = tutorChats,
        )

        return ProgressSummary(
            flashcardsReviewed = flashcardsReviewed,
            quizzesSubmitted = quizzesSubmitted,
            tasksCompleted = tasksCompleted,
            problemsSolved = problemsSolved,
            tutorChats = tutorChats,
            totalEvents = filtered.size,
            streakDays = streakDays,
            goalTarget = safeTarget,
            goalCompleted = goalCompleted,
            goalPercent = goalPercent,
            topics = topics,
            recommendation = recommendation,
        )
    }

    private fun computeStreakDays(timestamps: List<Long>, nowMillis: Long): Int {
        if (timestamps.isEmpty()) return 0
        val activeDays = timestamps.map { Math.floorDiv(it, MILLIS_PER_DAY) }.toHashSet()
        val today = Math.floorDiv(nowMillis, MILLIS_PER_DAY)
        var cursor = when {
            today in activeDays -> today
            (today - 1L) in activeDays -> today - 1L
            else -> return 0
        }
        var streak = 0
        while (cursor in activeDays) {
            streak++
            cursor--
        }
        return streak
    }

    private fun pickRecommendation(
        totalEvents: Int,
        flashcardsReviewed: Int,
        quizzesSubmitted: Int,
        tasksCompleted: Int,
        tutorChats: Int,
    ): ProgressRecommendation {
        if (totalEvents == 0) return ProgressRecommendation.START_LEARNING
        val buckets = listOf(
            ProgressRecommendation.REVIEW_FLASHCARDS to flashcardsReviewed,
            ProgressRecommendation.PRACTICE_QUIZ to quizzesSubmitted,
            ProgressRecommendation.COMPLETE_PLANNED_TASKS to tasksCompleted,
            ProgressRecommendation.USE_AI_TUTOR to tutorChats,
        )
        val lowest = buckets.minBy { it.second }
        return if (lowest.second == 0) lowest.first else ProgressRecommendation.KEEP_STREAK
    }
}
