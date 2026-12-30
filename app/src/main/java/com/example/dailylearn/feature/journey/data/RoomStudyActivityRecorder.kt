package com.example.dailylearn.feature.journey.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.RecordResult
import com.example.dailylearn.core.domain.repository.StudyActivityRecorder
import com.example.dailylearn.core.domain.repository.StudyCompletionEvent
import com.example.dailylearn.feature.journey.domain.StudyEventValidator

internal class RoomStudyActivityRecorder(
    private val dao: StudyJourneyDao,
    private val activeUserId: () -> String?,
) : StudyActivityRecorder {
    override suspend fun record(event: StudyCompletionEvent): RecordResult {
        if (!StudyEventValidator.isValid(event)) throw StudyDataException(ErrorCode.INVALID_INPUT)
        if (activeUserId() != event.userId) throw StudyDataException(ErrorCode.FORBIDDEN)
        val row = RecordedActivity(event.userId, event.eventId, event.workspaceId, event.sessionId,
            event.activityType.name, event.localDate, event.timeZoneId, event.completedAt, event.topic)
        return if (dao.record(row) {
                if (activeUserId() != event.userId) throw StudyDataException(ErrorCode.FORBIDDEN)
            }) RecordResult.RECORDED else RecordResult.DUPLICATE
    }
}
