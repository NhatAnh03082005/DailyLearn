package com.example.dailylearn.feature.journey.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.feature.journey.domain.StudyActivity
import com.example.dailylearn.feature.journey.domain.StudyJourney
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class RoomStudyJourney(
    private val dao: StudyJourneyDao,
    private val userId: String,
    private val activeUserId: () -> String?,
) : StudyJourney {
    override fun observeDates(): Flow<List<String>> = dao.observeDates(userId).map { dates ->
        checkProfile()
        dates
    }

    override fun observeActivities(localDate: String): Flow<List<StudyActivity>> =
        dao.observeActivities(userId, localDate).map { rows ->
            checkProfile()
            rows.map { StudyActivity(it.eventId, it.activityType, it.completedAt, it.topic) }
        }

    private fun checkProfile() {
        if (activeUserId() != userId) throw StudyDataException(ErrorCode.FORBIDDEN)
    }
}
