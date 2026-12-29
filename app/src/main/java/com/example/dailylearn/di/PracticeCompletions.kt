package com.example.dailylearn.di

import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.flashcard.domain.DeckStore
import com.example.dailylearn.feature.flashcard.domain.ReviewCompletion
import com.example.dailylearn.feature.practice.domain.Attempt
import com.example.dailylearn.feature.practice.domain.AttemptStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/** C5 adapter at the composition root until the shared recorder and P07 are agreed. */
internal data class PracticeCompletion(
    val userId: String,
    val workspaceId: String,
    val activityType: String,
    val sessionId: String,
    val completedAt: String,
    val localDate: String,
    val timeZoneId: String,
    val topic: String,
    val ratedCardCount: Int? = null,
    val answeredQuestionCount: Int? = null,
) {
    val eventId get() = "study:$activityType:$sessionId"
}

private fun Long.formatIn(zone: String, pattern: String) =
    SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone(zone) }.format(Date(this))

private fun Long.timestamp() = formatIn("UTC", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")

internal fun ReviewCompletion.event(owner: StudySession) = PracticeCompletion(
    owner.userId, owner.workspaceId, "FLASHCARD_REVIEW", sessionId, completedAtMillis.timestamp(),
    completedAtMillis.formatIn(timeZoneId, "yyyy-MM-dd"), timeZoneId, topic, ratedCardCount = ratedCardCount,
)

internal fun Attempt.event(owner: StudySession): PracticeCompletion? {
    val time = submittedAtMillis ?: return null
    if (answers.isEmpty()) return null
    val zone = requireNotNull(timeZoneId)
    val type = if (exam.deckId == null) "EXAM_SUBMISSION" else "QUIZ_SUBMISSION"
    return PracticeCompletion(owner.userId, owner.workspaceId, type, id, time.timestamp(),
        time.formatIn(zone, "yyyy-MM-dd"), zone, exam.title, answeredQuestionCount = answers.size)
}

/** Collect in the active session. Return from record only for RECORDED or DUPLICATE.
 * A failure leaves the row pending so a new collection replays the same ID.
 */
internal suspend fun deliverPracticeCompletions(
    session: StudySession,
    decks: DeckStore,
    attempts: AttemptStore,
    record: suspend (PracticeCompletion) -> Unit,
) = coroutineScope {
    launch {
        decks.pendingReviews(session).conflate().collect { rows ->
            for (review in rows) {
                record(review.event(session))
                decks.markDelivered(session, review.sessionId)
            }
        }
    }
    attempts.pending(session).conflate().collect { rows ->
        for (attempt in rows) {
            record(attempt.event(session) ?: continue)
            attempts.acknowledge(session, attempt.id)
        }
    }
}
