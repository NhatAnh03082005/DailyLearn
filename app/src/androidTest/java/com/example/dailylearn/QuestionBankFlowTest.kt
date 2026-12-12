package com.example.dailylearn

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test

class QuestionBankFlowTest {
    @get:Rule val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun addsEditsAndReadsQuestionAfterRecreation() {
        val testId = System.nanoTime()
        val question = "Derivative of x²? $testId"
        val editedTopic = "Power rule $testId"
        click(R.string.feature_assessment)
        click(R.string.assessment_bank)
        click(R.string.assessment_add_question)
        click(R.string.assessment_save)
        await(label(R.string.assessment_bank_invalid)).performScrollTo().assertIsDisplayed()
        replace(R.string.exercise_question, question)
        replace(R.string.assessment_topic, "Calculus")
        listOf("x", "2x", "x²", "2").forEachIndexed { index, option ->
            replace(R.string.assessment_option, option, index + 1)
        }
        click(R.string.assessment_mark_correct, 2)
        click(R.string.assessment_save)
        await(question).performScrollTo().performClick()
        replace(R.string.assessment_topic, editedTopic)
        click(R.string.assessment_save)
        await(editedTopic).performScrollTo().assertIsDisplayed()
        app.activityRule.scenario.recreate()
        await(question).performScrollTo().performClick()
        await(editedTopic).performScrollTo().assertIsDisplayed()
    }

    private fun replace(resource: Int, value: String, vararg args: Any) =
        await(label(resource, *args)).performScrollTo().performTextReplacement(value)

    private fun click(resource: Int, vararg args: Any) = await(label(resource, *args)).performScrollTo().performClick()

    private fun label(resource: Int, vararg args: Any) = app.activity.getString(resource, *args)

    private fun await(value: String) = app.onNodeWithText(value).also {
        app.waitUntil(5_000) { app.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty() }
    }
}
