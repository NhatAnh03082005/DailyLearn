package com.example.dailylearn.feature.journey

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.dailylearn.core.domain.repository.ActivityType
import com.example.dailylearn.core.domain.repository.StudyCompletionEvent
import com.example.dailylearn.feature.journey.data.RoomStudyActivityRecorder
import com.example.dailylearn.feature.journey.data.RoomStudyJourney
import com.example.dailylearn.feature.journey.data.StudyJourneyDatabase
import com.example.dailylearn.feature.journey.presentation.StudyCalendarScreen
import com.example.dailylearn.feature.journey.presentation.StudyCalendarViewModel
import com.example.dailylearn.feature.journey.presentation.StudyDayDetailScreen
import com.example.dailylearn.ui.theme.DailyLearnTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

class StudyCalendarIntegrationTest {
    @get:Rule val app = createComposeRule()

    @Test fun recordedEventAppearsOnDayDetail() {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StudyJourneyDatabase::class.java).build()
        try {
            val profile = MutableStateFlow<String?>("learner")
            val recorder = RoomStudyActivityRecorder(db.journey()) { profile.value }
            runBlocking {
                recorder.record(StudyCompletionEvent("event", "learner", "course", ActivityType.QUIZ_SUBMISSION,
                    "attempt", "2026-12-12T05:00:00.000Z", "2026-12-12", "Asia/Ho_Chi_Minh",
                    "Calculus practice", answeredQuestionCount = 2))
            }
            val model = StudyCalendarViewModel(RoomStudyJourney(db.journey(), "learner", profile)) { "2026-12-12" }
            val detail = mutableStateOf(false)
            app.setContent {
                DailyLearnTheme {
                    if (detail.value) StudyDayDetailScreen(model, "2026-12-12", { detail.value = false }, {})
                    else StudyCalendarScreen(model, {}, { detail.value = true })
                }
            }
            app.waitUntil(15_000) { app.onAllNodes(hasText("12") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
            app.onAllNodes(hasText("12") and hasClickAction())[0].performScrollTo().performClick()
            app.waitUntil(15_000) { app.onAllNodes(hasText("Calculus practice")).fetchSemanticsNodes().isNotEmpty() }
            app.onNodeWithText("Calculus practice").performScrollTo().assertExists()
        } finally {
            db.close()
        }
    }
}
