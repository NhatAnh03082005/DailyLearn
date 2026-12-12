package com.example.dailylearn

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test

class AssessmentPreviewTest {
    @get:Rule val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun previewsShowLabelDisableActionsAndReturnToAssessment() {
        await(R.string.feature_assessment).performClick()
        listOf(
            R.string.assessment_generation to R.string.assessment_generate,
            R.string.assessment_mistake_review to R.string.assessment_practice_again,
            R.string.assessment_image_solve to R.string.assessment_choose_image,
        ).forEach { (entry, disabledAction) ->
            await(entry).performScrollTo().performClick()
            await(R.string.assessment_preview_label).assertIsDisplayed()
            await(disabledAction).performScrollTo().assertIsNotEnabled()
            await(R.string.back).performClick()
            await(R.string.solve_exercise).performScrollTo().assertIsDisplayed()
        }
    }

    private fun await(id: Int) = app.activity.getString(id).let { label ->
        app.waitUntil(5_000) { app.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText(label)
    }
}
