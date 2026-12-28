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
import com.example.dailylearn.core.domain.repository.FlashcardDraftBatch
import com.example.dailylearn.core.domain.repository.FlashcardDraftOrigin
import com.example.dailylearn.ui.theme.DailyLearnTheme
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun sendsOnlyTheReviewedSelectionToPractice() {
        val question = "Differentiate x²."
        val selected = "Use the power rule."
        val solution = "$selected The derivative is 2x."
        val received = AtomicReference<FlashcardDraftBatch>()
        compose.setContent {
            DailyLearnTheme {
                SolutionDraftAction(question, solution, onReviewFlashcards = { received.set(it) })
            }
        }
        node(R.string.assessment_draft_open).performClick()
        compose.onNode(hasText(solution))
            .performSemanticsAction(SemanticsActions.SetSelection) { it(0, selected.length, false) }
        node(R.string.assessment_draft_flashcard).performClick()
        assertNull(received.get())
        node(R.string.reader_document_send_for_review).performClick()
        compose.waitUntil(5_000) { received.get() != null }
        val batch = requireNotNull(received.get())
        assertEquals(FlashcardDraftOrigin.SOLUTION, batch.origin)
        assertTrue(batch.batchId.isNotBlank())
        assertEquals(question, batch.drafts.single().question)
        assertEquals(selected, batch.drafts.single().answer)
    }

    private fun node(id: Int) = compose.onNodeWithText(
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id),
    )
}
