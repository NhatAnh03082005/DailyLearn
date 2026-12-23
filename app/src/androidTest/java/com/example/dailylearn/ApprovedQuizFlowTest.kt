package com.example.dailylearn

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test

class ApprovedQuizFlowTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun runsApprovedPackShowsMistakeCreatesCardAndPersists() {
        awaitText(label(R.string.nav_practice)).performClick()
        click(R.string.viet_approved_quiz_title)
        awaitText(label(R.string.viet_start_approved_quiz))
        // Starting and canceling must return cleanly to pack overview without trapping the user.
        click(R.string.viet_start_approved_quiz)
        click(R.string.viet_cancel)
        awaitText(label(R.string.viet_start_approved_quiz)).scrollIfNeeded().assertIsDisplayed()
        click(R.string.viet_start_approved_quiz)

        // Submit immediately without answering to confirm zero-answered rule doesn't light today's flame.
        repeat(9) { click(R.string.assessment_quiz_next) }
        click(R.string.viet_quiz_submit)
        awaitText(label(R.string.viet_quiz_zero_answered)).scrollIfNeeded().assertIsDisplayed()
        awaitText(label(R.string.viet_quiz_wrong_heading, 10)).scrollIfNeeded().assertIsDisplayed()

        // Create a flashcard directly from the first wrong answer.
        app.onAllNodesWithText(label(R.string.viet_create_flashcard))[0].scrollIfNeeded().performClick()
        click(R.string.viet_save)
        awaitText(label(R.string.viet_flashcard_created)).scrollIfNeeded().assertIsDisplayed()

        // Return to overview and verify the attempt persists in history across recreate.
        app.onAllNodesWithText(label(R.string.back)).onFirst().scrollIfNeeded().performClick()
        awaitText(label(R.string.viet_attempt_history)).scrollIfNeeded().assertIsDisplayed()
        app.activityRule.scenario.recreate()
        awaitText(label(R.string.viet_attempt_history)).scrollIfNeeded().assertIsDisplayed()
        awaitText(label(R.string.viet_mistake_notebook_title)).scrollIfNeeded().assertIsDisplayed()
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
