package com.example.dailylearn

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test

class QuizFlowTest {
    @get:Rule val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun completesSampleQuizAndReloadsScore() {
        click(R.string.feature_assessment)
        click(R.string.assessment_quiz)
        await(label(R.string.assessment_start_quiz))
        val sample = label(R.string.assessment_start_sample_quiz)
        if (app.onAllNodesWithText(sample).fetchSemanticsNodes().isNotEmpty()) {
            await(sample).performScrollTo().performClick()
        } else click(R.string.assessment_start_quiz)
        await("2x").performScrollTo().performClick()
        click(R.string.assessment_quiz_next)
        await("3x").performScrollTo().performClick()
        click(R.string.assessment_quiz_submit)
        val score = label(R.string.assessment_quiz_score, 1, 2, 50)
        await(score).performScrollTo().assertIsDisplayed()
        await(label(R.string.assessment_quiz_locked)).performScrollTo().assertIsDisplayed()
        app.activityRule.scenario.recreate()
        click(R.string.assessment_quiz_attempt, 1, 1, 2)
        await(score).performScrollTo().assertIsDisplayed()
    }

    private fun label(resource: Int, vararg args: Any) = app.activity.getString(resource, *args)
    private fun click(resource: Int, vararg args: Any) = await(label(resource, *args)).performScrollTo().performClick()
    private fun await(value: String) = app.onNodeWithText(value).also {
        app.waitUntil(5_000) { app.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty() }
    }
}
