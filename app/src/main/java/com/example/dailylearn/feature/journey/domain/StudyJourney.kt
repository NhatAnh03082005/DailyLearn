package com.example.dailylearn.feature.journey.domain

import kotlinx.coroutines.flow.Flow

data class StudyActivity(
    val eventId: String,
    val activityType: String,
    val completedAt: String,
    val topic: String,
)

interface StudyJourney {
    fun observeDates(): Flow<List<String>>
    fun observeActivities(localDate: String): Flow<List<StudyActivity>>
}
