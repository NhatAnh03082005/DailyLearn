package com.example.dailylearn.feature.journey

import android.content.Intent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.MainActivity
import com.example.dailylearn.R
import com.example.dailylearn.feature.journey.data.FlameReminders
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test

class FlameReminderNavigationTest {
    @get:Rule val app = createEmptyComposeRule()
    @Test fun notificationActionOpensPracticeAndSurvivesRecreation() {
        assumeFalse(BuildConfig.FIREBASE_AUTH)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, MainActivity::class.java).setAction(FlameReminders.OPEN_PRACTICE)
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            val practice = context.getString(R.string.practice_heading)
            app.waitUntil(20_000) { app.onAllNodes(hasText(practice)).fetchSemanticsNodes().isNotEmpty() }
            app.onNodeWithText(practice).performScrollTo().assertExists()
            scenario.recreate()
            app.waitUntil(20_000) { app.onAllNodes(hasText(practice)).fetchSemanticsNodes().isNotEmpty() }
        }
    }
}
