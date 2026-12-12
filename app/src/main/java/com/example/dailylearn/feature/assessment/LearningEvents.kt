package com.example.dailylearn.feature.assessment

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.StudySession
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal data class LearningEvent(
    val eventId: String,
    val workspaceId: String,
    val featureId: String,
    val occurredAt: String,
    val topic: String,
)

internal fun interface LearningEventSink {
    // The authenticated adapter must deduplicate by eventId and verify the active account.
    suspend fun publish(userId: String, event: LearningEvent)
}

internal class FirebaseAssessmentSession(
    private val activeSession: () -> StudySession?,
    private val loadIdToken: suspend (userId: String) -> String?,
) {
    fun current(): StudySession? = activeSession()

    fun checkScope(owner: StudySession) {
        val active = activeSession()
        if (active?.userId != owner.userId) throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        if (active.workspaceId != owner.workspaceId) throw StudyDataException(ErrorCode.FORBIDDEN)
    }

    suspend fun authenticate(owner: StudySession): AuthenticatedSolveSession {
        checkScope(owner)
        val token = loadIdToken(owner.userId)?.takeIf {
            it.isNotBlank() && it.length <= 8192 && it.none(Char::isWhitespace)
        } ?: throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        checkScope(owner)
        return AuthenticatedSolveSession(owner, token)
    }
}

internal class AuthenticatedLearningEventSink(
    private val owner: StudySession,
    private val session: FirebaseAssessmentSession,
    private val send: suspend (idToken: String, event: LearningEvent) -> Unit,
) : LearningEventSink {
    override suspend fun publish(userId: String, event: LearningEvent) {
        if (userId != owner.userId || event.workspaceId != owner.workspaceId) {
            throw StudyDataException(ErrorCode.FORBIDDEN)
        }
        send(session.authenticate(owner).idToken, event)
    }
}

internal fun learningEvent(id: String, workspaceId: String, feature: String, millis: Long, topic: String): LearningEvent {
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT)
    format.timeZone = TimeZone.getTimeZone("UTC")
    return LearningEvent(id, workspaceId, feature, format.format(Date(millis)), topic)
}

internal fun assessmentScopeKey(owner: StudySession): String =
    "${owner.userId.length}:${owner.userId}${owner.workspaceId}"
