package com.example.dailylearn

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import com.example.dailylearn.core.data.LearningEventRepository
import com.example.dailylearn.core.data.local.DailyLearnDatabase
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.flashcard.Flashcard
import com.example.dailylearn.feature.flashcard.FlashcardDeck
import com.example.dailylearn.feature.flashcard.FlashcardScreen
import com.example.dailylearn.feature.flashcard.FlashcardViewModel
import com.example.dailylearn.feature.flashcard.ReviewRating
import com.example.dailylearn.feature.flashcard.data.FlashcardPdfExporter
import com.example.dailylearn.feature.flashcard.data.FlashcardRepository
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FlashcardSeminarTest {
    @get:Rule
    val app = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun opensNewCardForEditingAndRecordsOneReviewEvent() {
        val context = app.activity.applicationContext
        val database = Room.inMemoryDatabaseBuilder(context, DailyLearnDatabase::class.java).build()
        val repository = FlashcardRepository(database)
        val deck = FlashcardDeck("student", "math", "derivatives", "Đạo hàm")
        val seed = Flashcard("seed", "Đạo hàm của x² là gì?", "2x")
        val newQuestion = "Đạo hàm của x³ là gì?"
        val editedAnswer = "Áp dụng quy tắc lũy thừa, kết quả là 3x²."

        try {
            app.setContent {
                val model = viewModel {
                    FlashcardViewModel(repository, FlashcardPdfExporter(context.contentResolver), deck, listOf(seed))
                }
                FlashcardScreen(
                    model = model,
                    onOpenCitation = {},
                    onOpenAiPreview = {},
                    onOpenVoicePreview = {},
                    onBack = {},
                )
            }

            awaitText(seed.question).assertIsDisplayed()
            click(R.string.flashcard_add)
            app.onNodeWithText(label(R.string.flashcard_question)).performTextReplacement(newQuestion)
            app.onNodeWithText(label(R.string.flashcard_answer)).performTextReplacement("3x²")
            saveEditor()

            awaitText(newQuestion).assertIsDisplayed()
            click(R.string.flashcard_edit)
            app.onNodeWithText(label(R.string.flashcard_answer)).performTextReplacement(editedAnswer)
            saveEditor()
            click(R.string.show_answer)
            awaitText(editedAnswer).assertIsDisplayed()
            click(R.string.flashcard_rating_good)
            awaitText(label(R.string.flashcard_review_saved)).performScrollTo().assertIsDisplayed()
            awaitText(label(R.string.flashcard_rating_good)).assertIsNotEnabled()

            runBlocking {
                val card = repository.observeCards(deck).first().single { it.question == newQuestion }
                assertEquals(editedAnswer, card.answer)
                val progress = repository.observeReviewProgress(deck).first().getValue(card.cardId)
                assertEquals(ReviewRating.GOOD, progress.rating)
                assertEquals(259_200_000L, progress.nextReviewAtMillis - progress.reviewedAtMillis)

                val session = StudySession(deck.userId, "Học viên", deck.workspaceId, "Toán")
                val events = LearningEventRepository(database.learningEventDao())
                val event = events.observeEvents(session).first().single()
                val utcFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT)
                    .apply { timeZone = TimeZone.getTimeZone("UTC") }
                assertEquals(progress.reviewedAtMillis, utcFormat.parse(event.occurredAt)?.time)
                assertEquals(deck.workspaceId, event.workspaceId)
                assertEquals("F13", event.featureId)
                assertEquals(deck.title, event.topic)
            }
        } finally {
            app.activityRule.scenario.close()
            database.close()
        }
    }

    private fun label(resource: Int) = app.activity.getString(resource)

    private fun click(resource: Int) = awaitText(label(resource)).performClick()

    private fun saveEditor() {
        click(R.string.flashcard_save)
        app.waitUntil(timeoutMillis = 5_000) {
            app.onAllNodesWithText(label(R.string.flashcard_save)).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun awaitText(text: String) = app.onNodeWithText(text).also {
        app.waitUntil(timeoutMillis = 5_000) {
            app.onAllNodesWithText(text).fetchSemanticsNodes().size == 1
        }
    }
}
