package com.example.dailylearn.di

import android.content.Context
import android.database.sqlite.SQLiteException
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.ActivityType
import com.example.dailylearn.core.domain.repository.StudyCompletionEvent
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.practice.data.attemptStore
import kotlinx.coroutines.delay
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

private fun Long.formatIn(zone: String, pattern: String) =
    SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone(zone) }.format(Date(this))

private fun Long.timestamp() = formatIn("UTC", "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")

internal fun ReviewCompletion.event(owner: StudySession) = StudyCompletionEvent(
    "study:FLASHCARD_REVIEW:$sessionId", owner.userId, owner.workspaceId, ActivityType.FLASHCARD_REVIEW, sessionId, completedAtMillis.timestamp(),
    completedAtMillis.formatIn(timeZoneId, "yyyy-MM-dd"), timeZoneId, topic, ratedCardCount = ratedCardCount,
)

internal fun Attempt.event(owner: StudySession): StudyCompletionEvent? {
    val time = submittedAtMillis ?: return null
    if (answers.isEmpty()) return null
    val zone = requireNotNull(timeZoneId)
    val type = if (exam.deckId == null) ActivityType.EXAM_SUBMISSION else ActivityType.QUIZ_SUBMISSION
    return StudyCompletionEvent("study:$type:$id", owner.userId, owner.workspaceId, type, id, time.timestamp(),
        time.formatIn(zone, "yyyy-MM-dd"), zone, exam.title, answeredQuestionCount = answers.size)
}

/** Collect in the active session. Return from record only for RECORDED or DUPLICATE.
 * A failure leaves the row pending so a new collection replays the same ID.
 */
internal suspend fun deliverPracticeCompletions(
    session: StudySession,
    decks: DeckStore,
    attempts: AttemptStore,
    record: suspend (StudyCompletionEvent) -> Unit,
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

internal suspend fun recordPractice(
    context: Context,
    owner: StudySession,
    decks: DeckStore,
    activeUser: () -> String?,
) {
    val recorder = StudyJourneyModule.recorder(context, activeUser)
    val attempts = attemptStore(context)
    while (activeUser() == owner.userId) {
        try {
            deliverPracticeCompletions(owner, decks, attempts) { event ->
                try {
                    recorder.record(event)
                } catch (failure: StudyDataException) {
                    // C5 invalid events are terminal. Leave other failures pending.
                    if (failure.code != ErrorCode.INVALID_INPUT) throw failure
                }
            }
            return
        } catch (failure: StudyDataException) {
            if (failure.code == ErrorCode.FORBIDDEN) return
        } catch (_: SQLiteException) {
            // Recollect the durable queues after a transient database error.
        }
        delay(5_000)
    }
}
