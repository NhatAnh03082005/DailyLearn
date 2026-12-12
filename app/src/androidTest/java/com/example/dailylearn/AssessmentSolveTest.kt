package com.example.dailylearn

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test

class AssessmentSolveTest {
    @get:Rule val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun fixtureValidationOfflineQuotaAndRetryToPdf() {
        click(R.string.feature_assessment)
        replaceQuestion("")
        click(R.string.solve_exercise)
        await(R.string.error_invalid_input).assertIsDisplayed()
        replaceQuestion("offline")
        click(R.string.solve_exercise)
        await(R.string.error_offline).assertIsDisplayed()
        replaceQuestion("quota")
        click(R.string.solve_exercise)
        await(R.string.error_quota).assertIsDisplayed()
        replaceQuestion("Tính đạo hàm của x^2.")
        click(R.string.solve_exercise)
        await(R.string.exercise_answer, "2x").assertIsDisplayed()
        await(R.string.open_source_page, 2).performClick()
        val page = app.activity.getString(R.string.source_page, 2)
        app.waitUntil(5_000) { app.onAllNodesWithContentDescription(page).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun replaceQuestion(value: String) = await(R.string.exercise_question).performTextReplacement(value)
    private fun click(resource: Int) = await(resource).performClick()

    private fun await(resource: Int, vararg args: Any) =
        app.activity.getString(resource, *args).let { value ->
            app.waitUntil(5_000) { app.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty() }
            app.onNodeWithText(value)
        }
}
