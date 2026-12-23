package com.example.dailylearn

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test

class PetStreakFlowTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun completingApprovedQuizLightsFlameAndPersistsStreakAcrossRestart() {
        awaitText(label(R.string.viet_study_now)).scrollIfNeeded().performClick()
        click(R.string.viet_approved_quiz_title)
        click(R.string.viet_start_approved_quiz)

        // Answer at least 1 question (pick first visible option on question 1).
        app.onNodeWithText("Tốc độ thay đổi tức thời của hàm số tại điểm đó")
            .scrollIfNeeded().performClick()
        repeat(9) { click(R.string.assessment_quiz_next) }
        click(R.string.viet_quiz_submit)
        awaitText(label(R.string.viet_flame_lit_today)).scrollIfNeeded().assertIsDisplayed()

        // Navigate back to Home via TopAppBar and confirm flame + streak >= 1 persisted across recreate.
        app.onAllNodesWithText(label(R.string.back)).onLast().performClick()
        click(R.string.back)
        awaitText(label(R.string.viet_flame_lit_today)).scrollIfNeeded().assertIsDisplayed()
        app.activityRule.scenario.recreate()
        awaitText(label(R.string.viet_flame_lit_today)).scrollIfNeeded().assertIsDisplayed()
        awaitText(label(R.string.viet_streak_days, 1)).scrollIfNeeded().assertIsDisplayed()
    }

    private fun label(res: Int, vararg args: Any) = app.activity.getString(res, *args)
    private fun click(res: Int, vararg args: Any) = awaitText(label(res, *args)).scrollIfNeeded().performClick()
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.scrollIfNeeded() = apply {
        runCatching { performScrollTo() }
    }
    private fun awaitText(text: String) = app.onNodeWithText(text).also {
        app.waitUntil(15_000) { app.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
}
