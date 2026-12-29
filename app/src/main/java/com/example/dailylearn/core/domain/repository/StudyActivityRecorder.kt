package com.example.dailylearn.core.domain.repository

enum class ActivityType { FLASHCARD_REVIEW, QUIZ_SUBMISSION, EXAM_SUBMISSION }

data class StudyCompletionEvent(
    val eventId: String,
    val userId: String,
    val workspaceId: String,
    val activityType: ActivityType,
    val sessionId: String,
    val completedAt: String,
    val localDate: String,
    val timeZoneId: String,
    val topic: String,
    val ratedCardCount: Int? = null,
    val answeredQuestionCount: Int? = null,
)

enum class RecordResult { RECORDED, DUPLICATE }

interface StudyActivityRecorder {
    suspend fun record(event: StudyCompletionEvent): RecordResult
}
