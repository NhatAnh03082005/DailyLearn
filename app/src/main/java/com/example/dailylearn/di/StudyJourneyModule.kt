package com.example.dailylearn.di

import android.content.Context
import com.example.dailylearn.core.domain.repository.StudyActivityRecorder
import com.example.dailylearn.feature.journey.data.RoomStudyActivityRecorder
import com.example.dailylearn.feature.journey.data.RoomStudyJourney
import com.example.dailylearn.feature.journey.data.StudyJourneyDatabase
import com.example.dailylearn.feature.journey.domain.StudyJourney
import kotlinx.coroutines.flow.StateFlow

/** The composition root supplies the active profile for accounts and the guest profile. */
object StudyJourneyModule {
    fun recorder(context: Context, activeUserId: () -> String?): StudyActivityRecorder =
        RoomStudyActivityRecorder(StudyJourneyDatabase.get(context).journey(), activeUserId)

    fun journey(context: Context, userId: String, activeUserId: StateFlow<String?>): StudyJourney =
        RoomStudyJourney(StudyJourneyDatabase.get(context).journey(), userId, activeUserId)
}
