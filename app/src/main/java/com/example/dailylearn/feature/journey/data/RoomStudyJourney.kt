package com.example.dailylearn.feature.journey.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.feature.journey.domain.StudyActivity
import com.example.dailylearn.feature.journey.domain.StudyJourney
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

internal class RoomStudyJourney(
    private val dao: StudyJourneyDao,
    private val userId: String,
    private val activeUserId: StateFlow<String?>,
) : StudyJourney {
    override fun observeDates(): Flow<List<String>> = combine(dao.observeDates(userId), activeUserId) { dates, active ->
        checkProfile(active)
        dates
    }

    override fun observeActivities(localDate: String): Flow<List<StudyActivity>> =
        combine(dao.observeActivities(userId, localDate), activeUserId) { rows, active ->
            checkProfile(active)
            rows.map { StudyActivity(it.eventId, it.activityType, it.completedAt, it.topic) }
        }

    private fun checkProfile(active: String?) {
        if (active != userId) throw StudyDataException(ErrorCode.FORBIDDEN)
    }
}
