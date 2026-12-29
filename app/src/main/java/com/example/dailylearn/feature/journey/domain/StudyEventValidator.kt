package com.example.dailylearn.feature.journey.domain

import com.example.dailylearn.core.domain.repository.ActivityType
import com.example.dailylearn.core.domain.repository.StudyCompletionEvent
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object StudyEventValidator {
    private val zones = TimeZone.getAvailableIDs().toSet()

    fun isValid(event: StudyCompletionEvent): Boolean {
        val ids = listOf(event.eventId, event.userId, event.workspaceId, event.sessionId)
        if (ids.any { id -> id.isBlank() || id.length > 128 || id.any { it == '/' || it.code < 32 || it.code == 127 } }) return false
        if (event.topic.isBlank() || event.timeZoneId !in zones) return false
        if (event.ratedCardCount != null && event.ratedCardCount < 1) return false
        if (event.answeredQuestionCount != null && event.answeredQuestionCount < 1) return false
        if (event.activityType == ActivityType.FLASHCARD_REVIEW && (event.ratedCardCount ?: 0) < 1) return false
        if (event.activityType != ActivityType.FLASHCARD_REVIEW && (event.answeredQuestionCount ?: 0) < 1) return false
        if (!event.completedAt.matches(Regex("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z"))) return false
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val position = ParsePosition(0)
        val instant = parser.parse(event.completedAt, position) ?: return false
        if (position.index != event.completedAt.length) return false
        val local = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply {
            timeZone = TimeZone.getTimeZone(event.timeZoneId)
        }.format(instant)
        return local == event.localDate
    }
}
