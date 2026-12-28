package com.example.dailylearn.feature.assessment.presentation

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.ui.theme.DailyLearnTheme
import org.junit.Rule
import org.junit.Test

class SolutionDraftActionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun requiresSelectionAndPreviewsTheSelectedSolution() {
        val selection = "Use the power rule."
        compose.setContent {
            DailyLearnTheme {
                SolutionDraftAction("Differentiate x².", "$selection The derivative is 2x.")
            }
        }
        node(R.string.assessment_draft_open).performClick()
        node(R.string.assessment_draft_community).assertIsNotEnabled()
        compose.onNode(hasText("$selection The derivative is 2x."))
            .performSemanticsAction(SemanticsActions.SetSelection) { setSelection ->
                setSelection(0, selection.length, false)
            }
        node(R.string.assessment_draft_community).performClick()
        compose.onNodeWithText(selection).assertIsDisplayed()
        node(R.string.assessment_draft_community_pending).assertIsDisplayed()
    }

    private fun node(id: Int) = compose.onNodeWithText(
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id),
    )
}
