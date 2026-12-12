package com.example.dailylearn

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test

class DayOneSmokeTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun opensFiveFeaturesAndResolvesCitationToPdf() {
        click(R.string.feature_account)
        app.onNodeWithText("derivatives.pdf").assertIsDisplayed()
        app.onAllNodesWithText(label(R.string.open_pdf)).onFirst().performClick()
        assertPdfPage(1)
        click(R.string.back)
        click(R.string.back)

        click(R.string.feature_knowledge)
        click(R.string.search)
        if (BuildConfig.SEMINAR_SEARCH) {
            awaitText("Quy tắc lũy thừa: d/dx(x^n) = n*x^(n-1).").assertIsDisplayed()
        }
        click(R.string.open_source_page, 2)
        assertPdfPage(2)
        click(R.string.back)
        if (BuildConfig.SEMINAR_SEARCH) {
            val query = app.onNodeWithText(label(R.string.search_query))
            query.performTextReplacement("Cách lấy đạo hàm của biểu thức có số mũ?")
            click(R.string.search)
            awaitText("Quy tắc lũy thừa: d/dx(x^n) = n*x^(n-1).").assertIsDisplayed()
            click(R.string.open_source_page, 2)
            assertPdfPage(2)
            click(R.string.back)
            query.performTextReplacement("Tìm độ dốc đường cong tại một điểm")
            click(R.string.search)
            click(R.string.open_source_page, 1)
            assertPdfPage(1)
            click(R.string.back)
            query.performTextReplacement("sinh học phân tử")
            click(R.string.search)
            awaitText(label(R.string.search_empty)).assertIsDisplayed()
        }
        click(R.string.back)

        click(R.string.feature_flashcard)
        click(R.string.show_answer)
        app.onNodeWithText(label(R.string.hide_answer)).assertIsDisplayed()
        click(R.string.next_card)
        app.onNodeWithText(label(R.string.show_answer)).assertIsDisplayed()
        click(R.string.back)

        click(R.string.feature_assessment)
        click(R.string.solve_exercise)
        awaitText(label(R.string.exercise_answer, "2x")).assertIsDisplayed()
        click(R.string.back)

        click(R.string.feature_assistant)
        click(R.string.chat_send)
        awaitText(label(R.string.open_source_page, 1)).assertIsDisplayed()
    }

    @Test
    fun assistantCanRetryAfterFixtureError() {
        click(R.string.feature_assistant)
        app.onNodeWithText(label(R.string.chat_message)).performTextReplacement("quota")
        click(R.string.chat_send)
        app.onNodeWithText(label(R.string.error_quota)).assertIsDisplayed()
        app.onNodeWithText(label(R.string.chat_message))
            .performTextReplacement("Đạo hàm cho biết điều gì?")
        click(R.string.chat_send)
        awaitText(label(R.string.open_source_page, 1)).assertIsDisplayed()
    }

    @Test
    fun opensBothFlashcardPreviewsAndReturnsToDeck() {
        click(R.string.feature_flashcard)
        awaitText(label(R.string.flashcard_ai_preview)).performScrollTo().performClick()
        awaitText(label(R.string.flashcard_preview_in_development)).assertIsDisplayed()
        app.onNodeWithText(label(R.string.flashcard_ai_source)).assertIsDisplayed()
        app.onNodeWithText("5").performScrollTo().performClick().assertIsSelected()
        app.onNodeWithText(label(R.string.flashcard_ai_generate))
            .performScrollTo()
            .assertIsNotEnabled()
        app.onNodeWithText(label(R.string.flashcard_ai_sample)).assertExists()
        click(R.string.back)

        awaitText(label(R.string.flashcard_voice_preview)).performScrollTo().performClick()
        awaitText(label(R.string.flashcard_preview_in_development)).assertIsDisplayed()
        app.onNodeWithText(label(R.string.flashcard_voice_listen)).assertIsNotEnabled()
        app.onNodeWithText(label(R.string.flashcard_voice_record)).assertIsNotEnabled()
        app.onNodeWithText(label(R.string.flashcard_voice_sample_transcript)).assertExists()
        click(R.string.back)

        awaitText(label(R.string.flashcard_add)).performScrollTo().assertIsDisplayed()
    }

    private fun assertPdfPage(page: Int) {
        val description = label(R.string.source_page, page)
        app.waitUntil(timeoutMillis = 15_000) {
            app.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun click(resource: Int, vararg args: Any) = awaitText(label(resource, *args)).performClick()

    private fun awaitText(text: String) = app.onNodeWithText(text).also {
        app.waitUntil(timeoutMillis = 5_000) {
            app.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun label(resource: Int, vararg args: Any) = app.activity.getString(resource, *args)
}
