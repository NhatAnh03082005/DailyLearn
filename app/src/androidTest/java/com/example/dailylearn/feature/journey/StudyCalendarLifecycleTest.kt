package com.example.dailylearn.feature.journey

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.MainActivity
import com.example.dailylearn.R
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test

class StudyCalendarLifecycleTest {
    @get:Rule val app = createEmptyComposeRule()

    @Test fun calendarSurvivesActivityRecreation() {
        assumeFalse(BuildConfig.FIREBASE_AUTH)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val heading = context.getString(R.string.journey_calendar_title)
            app.waitUntil(15_000) { app.onAllNodes(hasText(heading)).fetchSemanticsNodes().isNotEmpty() }
            app.onNodeWithText(heading).performScrollTo().performClick()
            val legend = context.getString(R.string.journey_calendar_legend)
            app.waitUntil(15_000) { app.onAllNodes(hasText(legend)).fetchSemanticsNodes().isNotEmpty() }
            scenario.recreate()
            app.waitUntil(15_000) { app.onAllNodes(hasText(legend)).fetchSemanticsNodes().isNotEmpty() }
            app.onNodeWithText(legend).performScrollTo().assertIsDisplayed()
        }
    }
}
