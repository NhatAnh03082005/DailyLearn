package com.example.dailylearn

import androidx.activity.ComponentActivity
import androidx.compose.runtime.LaunchedEffect
import com.example.dailylearn.di.recordPractice
import com.example.dailylearn.di.provideCommunityDraftInbox
import com.example.dailylearn.feature.practice.presentation.QuestionDraftDialog
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isEnabled
import com.example.dailylearn.feature.journey.data.StudyJourneyDatabase
import com.example.dailylearn.feature.practice.data.attemptStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.di.PracticeHost
import com.example.dailylearn.feature.flashcard.data.deckStore
import com.example.dailylearn.feature.flashcard.domain.DeckImportRequest
import com.example.dailylearn.feature.flashcard.domain.DeckImportSource
import com.example.dailylearn.feature.flashcard.domain.SharedCard
import com.example.dailylearn.ui.theme.DailyLearnTheme
import java.util.UUID
import org.junit.Rule
import org.junit.Test

class PracticeJourneyTest {
    @get:Rule val app = createAndroidComposeRule<ComponentActivity>()

    @Test fun mistakeDraftOpensForTheSameOwnerWithReviewedText() {
        val owner = StudySession(UUID.randomUUID().toString(), "", "math", "")
        val inbox = provideCommunityDraftInbox(app.activity) { owner.userId }
        var opened: String? = null
        app.setContent {
            DailyLearnTheme {
                QuestionDraftDialog(owner, inbox, "mistake-001", "Original", { opened = it }, {})
            }
        }
        val editor = hasSetTextAction() and isEnabled()
        app.waitUntil(10_000) { app.onAllNodes(editor).fetchSemanticsNodes().isNotEmpty() }
        app.onNode(editor).performTextReplacement("Reviewed question")
        app.onNodeWithText(label(R.string.practice_save_draft)).performClick()
        app.waitUntil(10_000) { opened != null }
        runBlocking {
            val id = requireNotNull(opened)
            val draft = requireNotNull(inbox.get(owner, id))
            check(draft.body == "Reviewed question" && draft.origin == CommunityDraft.Origin.WRONG_ANSWER)
            check(inbox.get(owner.copy(workspaceId = "other"), id) == null)
        }
    }

    @Test fun studyImportedChatDeckSubmitOneWrongAndOpenSource() {
        val session = StudySession(UUID.randomUUID().toString(), "", "offline", "")
        val decks = deckStore(app.activity)
        val imported = runBlocking {
            decks.import(session, DeckImportRequest("quiz-chat-message", DeckImportSource.CHAT, "Multiplication",
                "Math", (1..12).map { SharedCard("7 times $it", (7 * it).toString()) }))
        }
        val context = app.activity.applicationContext
        app.setContent {
            LaunchedEffect(session) { recordPractice(context, session, decks) { session.userId } }
            DailyLearnTheme { PracticeHost(session, decks) }
        }
        click(R.string.practice_decks)
        scrollTo(R.string.decks_study)
        click(R.string.decks_study)
        repeat(10) { index ->
            click(R.string.decks_flip)
            click(if (index == 9) R.string.decks_quiz else R.string.decks_next)
        }
        val journey = StudyJourneyDatabase.get(context).journey()
        runBlocking { check(journey.observeDates(session.userId).first().isEmpty()) }
        click(R.string.attempt_start)
        val wrong = (2..10).map { (it * 7).toString() }
            .first { app.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText(wrong).performScrollTo().performClick()
        click(R.string.attempt_submit)
        app.onAllNodesWithText(label(R.string.attempt_submit)).onLast().performClick()
        val counts = app.activity.getString(R.string.attempt_counts, 0, 1, 9)
        await(counts)
        runBlocking {
            val attempt = attemptStore(context).history(session).single()
            check(attempt.exam.deckId == imported.deckId)
            check(attempt.exam.questions.map { it.prompt } == (1..10).map { "7 times $it" })
        }
        runBlocking {
            withTimeout(15_000) {
                val day = journey.observeDates(session.userId).first { it.isNotEmpty() }.single()
                attemptStore(context).pending(session).first { it.isEmpty() }
                check(journey.observeActivities(session.userId, day).first().single().activityType == "QUIZ_SUBMISSION")
            }
        }
        scrollTo(R.string.attempt_card)
        click(R.string.attempt_card)
        await(label(R.string.practice_source))
        app.waitUntil(10_000) { app.onAllNodesWithText("7 times 1\n\n7").fetchSemanticsNodes().isNotEmpty() }
        app.onNodeWithText("7 times 1\n\n7").assertIsDisplayed()
    }

    private fun label(id: Int) = app.activity.getString(id)

    private fun await(text: String) {
        app.waitUntil(15_000) { app.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun click(id: Int) {
        await(label(id))
        app.onAllNodesWithText(label(id)).onFirst().performScrollTo().performClick()
    }

    private fun scrollTo(id: Int) {
        app.waitUntil(15_000) { app.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().size == 1 }
        app.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label(id)))
    }
}
