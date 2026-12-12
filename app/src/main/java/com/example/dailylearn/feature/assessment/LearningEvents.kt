package com.example.dailylearn.feature.assessment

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

internal fun learningEvent(id: String, workspaceId: String, feature: String, millis: Long, topic: String): LearningEvent {
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT)
    format.timeZone = TimeZone.getTimeZone("UTC")
    return LearningEvent(id, workspaceId, feature, format.format(Date(millis)), topic)
}
