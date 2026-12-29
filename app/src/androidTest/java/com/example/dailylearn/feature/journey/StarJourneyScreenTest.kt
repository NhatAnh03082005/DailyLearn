package com.example.dailylearn.feature.journey

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.feature.journey.domain.StudyActivity
import com.example.dailylearn.feature.journey.domain.StudyJourney
import com.example.dailylearn.feature.journey.presentation.StarJourneyScreen
import com.example.dailylearn.feature.journey.presentation.StarJourneyViewModel
import com.example.dailylearn.ui.theme.DailyLearnTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class StarJourneyScreenTest {
    @get:Rule val app = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun emptyJourneyInvitesPracticeAndUpdatesWithStudyDays() {
        val dates = MutableStateFlow(emptyList<String>())
        var openedPractice = false
        val model = StarJourneyViewModel(object : StudyJourney {
            override fun observeDates() = dates
            override fun observeActivities(localDate: String) = flowOf(emptyList<StudyActivity>())
        })
        app.setContent { DailyLearnTheme { StarJourneyScreen(model, {}, { openedPractice = true }) } }
        val action = context.getString(R.string.star_start_action)
        app.waitUntil(10_000) { app.onAllNodes(hasText(action)).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText(action).performScrollTo().performClick()
        assertEquals(true, openedPractice)
        app.runOnIdle { dates.value = listOf("2026-12-01", "2026-12-03", "2026-12-05") }
        val scene = context.getString(R.string.star_scene_3_desc)
        app.waitUntil(10_000) { app.onAllNodes(hasText(scene)).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText(scene).performScrollTo().assertIsDisplayed()
        val first = context.getString(R.string.star_scene_1)
        app.onAllNodes(hasText(first, substring = true) and hasClickAction())[0].performScrollTo().performClick()
        app.onNodeWithText(context.getString(R.string.star_scene_1_desc)).assertIsDisplayed()
    }

    @Test fun failedLoadCanRetryAndChangedProfileDoesNotShowPreviousProgress() {
        val profile = MutableStateFlow("first")
        var calls = 0
        val model = StarJourneyViewModel(object : StudyJourney {
            override fun observeDates(): Flow<List<String>> = flow {
                calls++
                if (calls == 1) throw IllegalStateException("temporary")
                profile.map { id ->
                    if (id != "first") throw IllegalStateException("profile changed")
                    listOf("2026-12-01", "2026-12-02", "2026-12-03")
                }.collect { emit(it) }
            }
            override fun observeActivities(localDate: String) = flowOf(emptyList<StudyActivity>())
        })
        app.setContent { DailyLearnTheme { StarJourneyScreen(model, {}, {}) } }
        val retry = context.getString(R.string.journey_retry)
        app.waitUntil(10_000) { app.onAllNodes(hasText(retry)).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText(retry).performClick()
        val scene = context.getString(R.string.star_scene_3_desc)
        app.waitUntil(10_000) { app.onAllNodes(hasText(scene)).fetchSemanticsNodes().isNotEmpty() }
        app.runOnIdle { profile.value = "second" }
        app.waitUntil(10_000) { app.onAllNodes(hasText(retry)).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText(scene).assertDoesNotExist()
    }

    @Test fun leavingScreenClearsCachedProgressBeforeProfileChanges() {
        val profile = MutableStateFlow("first")
        val visible = mutableStateOf(true)
        val model = StarJourneyViewModel(object : StudyJourney {
            override fun observeDates() = profile.map { id ->
                if (id != "first") throw IllegalStateException("profile changed")
                listOf("2026-12-01", "2026-12-02", "2026-12-03")
            }
            override fun observeActivities(localDate: String) = flowOf(emptyList<StudyActivity>())
        })
        app.setContent { DailyLearnTheme { if (visible.value) StarJourneyScreen(model, {}, {}) } }
        val scene = context.getString(R.string.star_scene_3_desc)
        app.waitUntil(10_000) { app.onAllNodes(hasText(scene)).fetchSemanticsNodes().isNotEmpty() }
        app.runOnIdle { visible.value = false }
        app.waitUntil(10_000) { model.state.value.loading }
        app.runOnIdle { profile.value = "second"; visible.value = true }
        val retry = context.getString(R.string.journey_retry)
        app.waitUntil(10_000) { app.onAllNodes(hasText(retry)).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText(scene).assertDoesNotExist()
    }
}
