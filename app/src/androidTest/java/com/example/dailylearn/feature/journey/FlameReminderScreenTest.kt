package com.example.dailylearn.feature.journey

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.feature.journey.domain.FlameReminderSettings
import com.example.dailylearn.feature.journey.domain.FlameReminderSettingsRepository
import com.example.dailylearn.feature.journey.presentation.FlameReminderScreen
import com.example.dailylearn.feature.journey.presentation.FlameReminderViewModel
import com.example.dailylearn.ui.theme.DailyLearnTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class FlameReminderScreenTest {
    @get:Rule val app = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun showsSavedSettingsAndAllowsChangingTime() {
        val settings = MutableStateFlow(FlameReminderSettings(enabled = true, hour = 20, minute = 15))
        val model = FlameReminderViewModel(object : FlameReminderSettingsRepository {
            override fun observe() = settings
            override suspend fun setEnabled(enabled: Boolean) { settings.value = settings.value.copy(enabled = enabled) }
            override suspend fun setTime(hour: Int, minute: Int) { settings.value = settings.value.copy(hour = hour, minute = minute) }
        })
        app.setContent { DailyLearnTheme { FlameReminderScreen(model, {}) } }
        val change = context.getString(R.string.flame_time_change)
        app.waitUntil(10_000) { app.onAllNodes(hasText(change)).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText(change).performScrollTo().performClick()
        app.onNodeWithText(context.getString(R.string.flame_time_dialog)).assertIsDisplayed()
        app.onAllNodes(hasSetTextAction())[0].performTextReplacement("11")
        app.onAllNodes(hasSetTextAction())[1].performTextReplacement("30")
        app.onNodeWithText(context.getString(R.string.flame_save)).performClick()
        app.waitUntil(10_000) { settings.value.minute == 30 }
        assertTrue(settings.value.enabled && settings.value.hour != 20)
        val switch = context.getString(R.string.flame_enable)
        app.onNodeWithContentDescription(switch).performScrollTo().performClick()
        app.waitUntil(10_000) { !settings.value.enabled }
    }
}
