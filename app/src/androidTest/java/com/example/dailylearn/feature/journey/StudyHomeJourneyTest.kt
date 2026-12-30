package com.example.dailylearn.feature.journey

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.debug.StudyHome
import com.example.dailylearn.feature.journey.domain.CalendarMonth
import com.example.dailylearn.feature.journey.domain.StudyDayStatus
import com.example.dailylearn.feature.journey.presentation.CalendarUiState
import com.example.dailylearn.ui.theme.DailyLearnTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class StudyHomeJourneyTest {
    @get:Rule val app = createComposeRule()

    @Test fun homeShowsTodayStatusAndOpensCalendar() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val state = mutableStateOf(CalendarUiState(loading = false, selectedDate = "2026-12-12",
            today = "2026-12-12", month = CalendarMonth(2026, 12)))
        var destination = ""
        app.setContent { DailyLearnTheme { StudyHome(null, state.value) { destination = it } } }
        app.onNodeWithText(context.getString(R.string.journey_today_unlit)).assertIsDisplayed().performClick()
        assertEquals("journey/calendar", destination)
        app.runOnIdle { state.value = state.value.copy(status = StudyDayStatus(true, 3, 5)) }
        app.onNodeWithText(context.getString(R.string.journey_today_lit)).assertIsDisplayed()
    }
}
