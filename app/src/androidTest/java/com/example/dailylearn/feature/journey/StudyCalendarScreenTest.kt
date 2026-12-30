package com.example.dailylearn.feature.journey

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.feature.journey.domain.StudyActivity
import com.example.dailylearn.feature.journey.domain.StudyJourney
import com.example.dailylearn.feature.journey.presentation.StudyCalendarScreen
import com.example.dailylearn.feature.journey.presentation.StudyCalendarViewModel
import com.example.dailylearn.feature.journey.presentation.StudyDayDetailScreen
import com.example.dailylearn.ui.theme.DailyLearnTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class StudyCalendarScreenTest {
    @get:Rule val app = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun opensStudyDayAndReturnsToCalendar() {
        val fixture = object : StudyJourney {
            override fun observeDates(): Flow<List<String>> = flowOf(listOf("2026-12-12"))
            override fun observeActivities(localDate: String): Flow<List<StudyActivity>> = flowOf(
                if (localDate == "2026-12-12") listOf(StudyActivity("1", "QUIZ_SUBMISSION", "2026-12-12T12:00:00.000Z", "Calculus")) else emptyList(),
            )
        }
        val screen = mutableStateOf(false)
        var clickedDate = ""
        val model = StudyCalendarViewModel(fixture) { "2026-12-12" }
        app.setContent {
            DailyLearnTheme {
                if (screen.value) StudyDayDetailScreen(model, clickedDate, { screen.value = false }, {})
                else StudyCalendarScreen(model, {}, { clickedDate = it; screen.value = true })
            }
        }
        app.waitUntil(10_000) { app.onAllNodes(hasText("12") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        app.onAllNodes(hasText("12") and hasClickAction())[0].performScrollTo().performClick()
        assertEquals("2026-12-12", clickedDate)
        app.waitUntil(10_000) { app.onAllNodes(hasText("Calculus")).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText("Calculus").performScrollTo().assertIsDisplayed()
        app.onNodeWithText(context.getString(R.string.back)).performClick()
        app.onNodeWithText(context.getString(R.string.journey_calendar_legend)).performScrollTo().assertIsDisplayed()
    }

    @Test fun emptyDayOffersPracticeAndMonthNavigation() {
        val model = StudyCalendarViewModel(object : StudyJourney {
            override fun observeDates() = flowOf(emptyList<String>())
            override fun observeActivities(localDate: String) = flowOf(emptyList<StudyActivity>())
        }) { "2026-12-12" }
        val detail = mutableStateOf(false)
        var practiceOpened = false
        app.setContent {
            DailyLearnTheme {
                if (detail.value) StudyDayDetailScreen(model, "2026-12-12", { detail.value = false }, { practiceOpened = true })
                else StudyCalendarScreen(model, {}, { detail.value = true })
            }
        }
        val next = context.getString(R.string.journey_next_month)
        app.waitUntil(10_000) { app.onAllNodes(hasContentDescription(next)).fetchSemanticsNodes().isNotEmpty() }
        app.onAllNodes(hasContentDescription(next))[0].performClick()
        app.onNodeWithText(context.getString(R.string.journey_go_today)).performScrollTo().performClick()
        app.onAllNodes(hasText("12") and hasClickAction())[0].performScrollTo().performClick()
        app.onNodeWithText(context.getString(R.string.journey_start_studying)).performScrollTo().performClick()
        assertEquals(true, practiceOpened)
    }

    @Test fun unavailableHistoryCanBeRetried() {
        var attempts = 0
        val model = StudyCalendarViewModel(object : StudyJourney {
            override fun observeDates(): Flow<List<String>> = flow {
                attempts++
                if (attempts == 1) throw IllegalStateException("temporary")
                emit(emptyList())
            }
            override fun observeActivities(localDate: String) = flowOf(emptyList<StudyActivity>())
        }) { "2026-12-12" }
        app.setContent { DailyLearnTheme { StudyCalendarScreen(model, {}, {}) } }
        val retry = context.getString(R.string.journey_retry)
        app.waitUntil(10_000) { app.onAllNodes(hasText(retry)).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText(retry).performScrollTo().performClick()
        app.waitUntil(10_000) {
            app.onAllNodes(hasText(context.getString(R.string.journey_calendar_legend))).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(2, attempts)
    }

    @Test fun changingProfileRemovesPreviousActivities() {
        val profile = MutableStateFlow("first")
        val model = StudyCalendarViewModel(object : StudyJourney {
            override fun observeDates() = profile.map { id ->
                if (id != "first") throw IllegalStateException("session changed")
                listOf("2026-12-12")
            }
            override fun observeActivities(localDate: String) = profile.map { id ->
                if (id != "first") throw IllegalStateException("session changed")
                listOf(StudyActivity("1", "FLASHCARD_REVIEW", "2026-12-12T12:00:00.000Z", "Private topic"))
            }
        }) { "2026-12-12" }
        app.setContent { DailyLearnTheme { StudyDayDetailScreen(model, "2026-12-12", {}, {}) } }
        app.waitUntil(10_000) { app.onAllNodes(hasText("Private topic")).fetchSemanticsNodes().isNotEmpty() }
        app.runOnIdle { profile.value = "second" }
        val error = context.getString(R.string.journey_error)
        app.waitUntil(10_000) { app.onAllNodes(hasText(error)).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText("Private topic").assertDoesNotExist()
    }
}
