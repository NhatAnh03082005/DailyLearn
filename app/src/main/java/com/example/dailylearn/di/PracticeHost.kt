package com.example.dailylearn.di

import android.net.Uri
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.domain.repository.FlashcardDraft
import com.example.dailylearn.core.domain.repository.FlashcardDraftBatch
import com.example.dailylearn.core.domain.repository.FlashcardDraftOrigin
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.feature.flashcard.domain.DeckStore
import com.example.dailylearn.feature.flashcard.presentation.DeckScreen
import com.example.dailylearn.feature.practice.data.attemptStore
import com.example.dailylearn.feature.practice.data.examLibrary
import com.example.dailylearn.feature.practice.domain.Exam
import com.example.dailylearn.feature.practice.domain.QuizCard
import com.example.dailylearn.feature.practice.domain.cardQuiz
import com.example.dailylearn.feature.practice.presentation.AttemptScreen
import com.example.dailylearn.feature.practice.presentation.ExamLibraryScreen
import com.example.dailylearn.feature.practice.presentation.PracticeError
import com.example.dailylearn.feature.practice.presentation.QuestionDraftDialog
import com.example.dailylearn.feature.practice.presentation.SourceCardDialog
import java.util.UUID
import kotlinx.coroutines.launch

internal const val DECKS = "decks"
internal const val EXAMS = "exams"
internal const val HISTORY = "history"

// Keep the preview out of saved instance state. Started attempts live in Room.
internal class PracticeSelection : ViewModel() {
    var exam: Exam? = null
}

@Composable
internal fun PracticeHost(
    session: StudySession,
    decks: DeckStore,
    start: String = "practice",
    batchId: String? = null,
    documents: List<DocumentMetadata> = emptyList(),
    baseUrl: String? = null,
    token: suspend () -> String = { throw StudyDataException(ErrorCode.UNAUTHENTICATED) },
    community: CommunityDraftInbox? = null,
    openComposer: (String) -> Unit = {},
    onCitation: (Citation) -> Unit = {},
    onExit: () -> Unit = {},
    onShareDeck: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val library = remember(session, baseUrl) { examLibrary(context, baseUrl, token) }
    val attempts = remember { attemptStore(context) }
    val nav = rememberNavController()
    val selection = viewModel<PracticeSelection>()
    val quizTitle = stringResource(R.string.practice_card_quiz)
    var error by remember { mutableStateOf<ErrorCode?>(null) }
    val back: () -> Unit = { if (nav.previousBackStackEntry == null) onExit() else nav.popBackStack() }
    fun launchExam(exam: Exam) {
        selection.exam = exam
        nav.navigate("play") { launchSingleTop = true }
    }

    NavHost(nav, startDestination = start) {
        composable("practice") {
            FeatureScreen(stringResource(R.string.practice_title)) {
                Text(stringResource(R.string.practice_guest))
                listOf(DECKS to R.string.practice_decks, EXAMS to R.string.practice_exams,
                    HISTORY to R.string.practice_history).forEach { (route, label) ->
                    StudyPanel { Button({ nav.navigate(route) }) { Text(stringResource(label)) } }
                }
            }
        }
        listOf(DECKS, "review/{batch}").forEach { route ->
            composable(route) { entry ->
                DeckScreen(session, decks, entry.arguments?.getString("batch") ?: batchId, { deck, cards ->
                    val exam = cardQuiz(deck, quizTitle, cards.map { QuizCard(it.id, it.question, it.answer) })
                    if (exam == null) error = ErrorCode.INVALID_INPUT else launchExam(exam)
                }, back, onCitation, onShareDeck)
            }
        }
        composable(EXAMS) {
            ExamLibraryScreen(session, library, documents, ::launchExam, back, onCitation)
        }
        listOf(HISTORY, "play").forEach { route ->
            composable(route) {
                val scope = rememberCoroutineScope()
                var source by remember { mutableStateOf<Pair<String, String>?>(null) }
                var prompt by remember { mutableStateOf<Pair<String, String>?>(null) }
                var submitting by remember { mutableStateOf(false) }
                AttemptScreen(session, attempts, if (route == HISTORY) null else selection.exam,
                    onCard = { deck, card -> source = deck to card },
                    onDraft = { item ->
                        if (!submitting) {
                            submitting = true
                            val id = UUID.randomUUID().toString()
                            val answer = item.options.single { it.id == item.correctOptionId }.text
                            val draft = FlashcardDraft(id, item.prompt, answer, item.citations)
                            val batch = FlashcardDraftBatch(id, FlashcardDraftOrigin.WRONG_ANSWER,
                                System.currentTimeMillis(), listOf(draft))
                            scope.launch {
                                try {
                                    val saved = decks.submit(session, batch)
                                    nav.navigate("review/${Uri.encode(saved)}")
                                } catch (failure: StudyDataException) {
                                    error = failure.code
                                } finally {
                                    submitting = false
                                }
                            }
                        }
                    },
                    onAsk = { id, item -> prompt = id to item.prompt },
                    onBack = back,
                    onCitation = onCitation,
                )
                source?.let { (deck, card) ->
                    SourceCardDialog({ decks.card(session, deck, card)?.let { it.question to it.answer } }) {
                        source = null
                    }
                }
                prompt?.let { (id, text) -> QuestionDraftDialog(session, community, id, text, openComposer) { prompt = null } }
            }
        }
    }
    error?.let { PracticeError(it) { error = null } }
}
