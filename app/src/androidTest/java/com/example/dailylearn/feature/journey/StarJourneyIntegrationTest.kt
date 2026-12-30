package com.example.dailylearn.feature.journey

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.core.domain.repository.ActivityType
import com.example.dailylearn.core.domain.repository.StudyCompletionEvent
import com.example.dailylearn.feature.journey.data.RoomStudyActivityRecorder
import com.example.dailylearn.feature.journey.data.RoomStudyJourney
import com.example.dailylearn.feature.journey.data.StudyJourneyDatabase
import com.example.dailylearn.feature.journey.presentation.StarJourneyScreen
import com.example.dailylearn.feature.journey.presentation.StarJourneyViewModel
import com.example.dailylearn.ui.theme.DailyLearnTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

class StarJourneyIntegrationTest {
    @get:Rule val app = createComposeRule()

    @Test fun recordedDaysUnlockSceneAndDuplicateDayAddsNoStar() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StudyJourneyDatabase::class.java).build()
        try {
            val profile = MutableStateFlow<String?>("learner")
            val recorder = RoomStudyActivityRecorder(db.journey()) { profile.value }
            fun event(id: String, day: String) = StudyCompletionEvent(id, "learner", "course", ActivityType.QUIZ_SUBMISSION,
                id, "${day}T05:00:00.000Z", day, "Asia/Ho_Chi_Minh", "Practice", answeredQuestionCount = 1)
            runBlocking {
                recorder.record(event("one", "2026-12-01"))
                recorder.record(event("two", "2026-12-03"))
                recorder.record(event("three", "2026-12-07"))
                recorder.record(event("another", "2026-12-07"))
            }
            val model = StarJourneyViewModel(RoomStudyJourney(db.journey(), "learner", profile))
            app.setContent { DailyLearnTheme { StarJourneyScreen(model, {}, {}) } }
            val count = context.resources.getQuantityString(R.plurals.star_count, 3, 3)
            app.waitUntil(15_000) { app.onAllNodes(hasText(count)).fetchSemanticsNodes().isNotEmpty() }
            app.onNodeWithText(context.getString(R.string.star_scene_3_desc)).performScrollTo().assertExists()
            app.runOnIdle { profile.value = "someone-else" }
            val error = context.getString(R.string.journey_error)
            app.waitUntil(10_000) { app.onAllNodes(hasText(error)).fetchSemanticsNodes().isNotEmpty() }
            app.onNodeWithText(count).assertDoesNotExist()
        } finally { db.close() }
    }
}
