package com.example.dailylearn.feature.flashcard.presentation

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.FlashcardDraftBatch
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.flashcard.ReviewRating
import com.example.dailylearn.feature.flashcard.domain.Deck
import com.example.dailylearn.feature.flashcard.domain.DeckStore
import com.example.dailylearn.feature.flashcard.domain.SharedCard
import com.example.dailylearn.feature.flashcard.domain.StudyCard
import com.example.dailylearn.feature.flashcard.domain.reviewIds
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class Edit { CREATE, RENAME, ADD, EDIT, DELETE, DELETE_CARD }

@Composable
internal fun DeckScreen(
    session: StudySession,
    store: DeckStore,
    batchId: String?,
    onQuiz: (String, List<StudyCard>) -> Unit,
    onBack: () -> Unit,
    onOpenCitation: (Citation) -> Unit = {},
    onShareDeck: ((String) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var decks by remember(session) { mutableStateOf(emptyList<Deck>()) }
    var selected by rememberSaveable(session) { mutableStateOf<String?>(null) }
    var pending by remember(session) { mutableStateOf(emptyList<String>()) }
    var batch by remember(session, batchId) { mutableStateOf<FlashcardDraftBatch?>(null) }
    var openBatch by rememberSaveable(session, batchId) { mutableStateOf(batchId) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<ErrorCode?>(null) }
    var message by rememberSaveable { mutableStateOf<Int?>(null) }
    var reviewing by rememberSaveable { mutableStateOf(false) }
    var index by rememberSaveable { mutableStateOf(-1) }
    var edit by rememberSaveable { mutableStateOf<Edit?>(null) }
    var cardId by rememberSaveable { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf<suspend () -> Unit>({}) }

    fun runAction(action: suspend () -> Unit = {}) {
        if (busy) return
        busy = true
        retry = action
        error = null
        message = null
        scope.launch {
            try {
                action()
                edit = null
                retry = {}
                decks = store.decks(session)
                pending = store.pendingDrafts(session)
                batch = openBatch?.let { store.get(session, it) }
                if (reviewing && decks.find { it.id == selected }?.review == null) {
                    reviewing = false
                    message = R.string.decks_done
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = (failure as? StudyDataException)?.code ?: ErrorCode.UNAVAILABLE
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(session, batchId) { runAction() }
    val deck = decks.find { it.id == selected } ?: decks.firstOrNull()
    val label = stringResource(R.string.decks_answer)
    var exporting by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val id = exporting
        if (uri != null && id != null) runAction {
            store.exportPdf(session, id, uri.toString(), label)
            message = R.string.decks_exported
        }
    }

    fun leave() {
        if (reviewing || index >= 0) {
            reviewing = false
            index = -1
        } else onBack()
    }
    BackHandler { leave() }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = ::leave) { Text(stringResource(R.string.decks_back)) }
        if (busy) CircularProgressIndicator()
        error?.let {
            StudyError(it)
            TextButton(onClick = { runAction(retry) }) { Text(stringResource(R.string.decks_retry)) }
        }
        message?.let { Text(stringResource(it)) }
        if (deck == null) return@Column
        val review = deck.review
        val quiz = deck.quizCards()
        val active = when {
            reviewing && review != null -> deck.cards.find { it.id == review.remaining.first() }
            index >= 0 -> quiz.getOrNull(index)
            else -> null
        }
        if (active != null) {
            StudyFace(active, if (reviewing) review?.remaining?.size ?: 0 else 10 - index,
                reviewing, busy, onOpenCitation, onNext = next@{
                    if (quiz.getOrNull(index)?.id != active.id) return@next
                    if (index == 9) {
                        index = -1
                        onQuiz(deck.id, quiz)
                    } else index++
                }, onRate = { rating ->
                    if (review != null) runAction { store.rate(session, deck.id, review, rating) }
                })
            return@Column
        }
        val due = reviewIds(deck.cards, System.currentTimeMillis())
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text(stringResource(R.string.decks_title), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    decks.forEach {
                        OutlinedButton(onClick = { selected = it.id }, enabled = deck.id != it.id && !busy) {
                            Text(it.title)
                        }
                    }
                    TextButton(onClick = { edit = Edit.CREATE }) { Text(stringResource(R.string.decks_new)) }
                }
                Text(deck.title, style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.decks_details, deck.topic, deck.cards.size))
                FlowRow {
                    if (onShareDeck != null) {
                        TextButton(enabled = deck.cards.isNotEmpty(), onClick = { onShareDeck(deck.id) }) {
                            Text(stringResource(R.string.community_deck_publish))
                        }
                    }
                    TextButton(onClick = { edit = Edit.RENAME }) { Text(stringResource(R.string.decks_edit)) }
                    TextButton(onClick = { edit = Edit.DELETE }) { Text(stringResource(R.string.decks_delete)) }
                    TextButton(enabled = deck.cards.isNotEmpty(), onClick = {
                        exporting = deck.id
                        launcher.launch("flashcards.pdf")
                    }) { Text(stringResource(R.string.decks_export)) }
                }
            }
            if (pending.isNotEmpty()) item {
                Text(stringResource(R.string.decks_drafts), style = MaterialTheme.typography.titleMedium)
                FlowRow {
                    pending.forEachIndexed { number, id ->
                        TextButton(onClick = { runAction { openBatch = id } }) {
                            Text(stringResource(R.string.decks_draft, number + 1))
                        }
                    }
                }
            }
            batch?.let { group ->
                items(group.drafts, key = { "draft-${it.draftId}" }) { draft ->
                    var question by rememberSaveable { mutableStateOf(draft.question) }
                    var answer by rememberSaveable { mutableStateOf(draft.answer) }
                    Fields(false, question, answer, { question = it }, { answer = it })
                    draft.citations.forEach { CitationLink(it, onOpenCitation) }
                    Button(enabled = !busy && question.isNotBlank() && answer.isNotBlank(), onClick = {
                        runAction {
                            store.approve(session, deck.id, group.batchId, draft.draftId, SharedCard(question, answer))
                        }
                    }) { Text(stringResource(R.string.decks_approve, deck.title)) }
                    HorizontalDivider()
                }
            }
            item {
                if (deck.cards.isEmpty()) Text(stringResource(R.string.decks_empty))
                else {
                    Button(enabled = !busy && (review != null || due.isNotEmpty()), onClick = {
                        selected = deck.id
                        runAction {
                            store.startReview(session, deck.id)
                            reviewing = true
                        }
                    }) {
                        Text(when {
                            review != null -> stringResource(R.string.decks_resume)
                            due.isEmpty() -> stringResource(R.string.decks_later)
                            else -> stringResource(R.string.decks_review, due.size)
                        })
                    }
                    if (quiz.isNotEmpty()) {
                        OutlinedButton(onClick = { selected = deck.id; index = 0 }) {
                            Text(stringResource(R.string.decks_study))
                        }
                    } else Text(stringResource(R.string.decks_need))
                }
                TextButton(onClick = { edit = Edit.ADD }) { Text(stringResource(R.string.decks_add)) }
            }
            items(deck.cards, key = { it.id }) { card ->
                HorizontalDivider()
                Text(card.question, style = MaterialTheme.typography.titleMedium)
                Text(card.answer)
                card.citations.forEach { CitationLink(it, onOpenCitation) }
                card.dueAtMillis?.let { Text(stringResource(R.string.decks_due, formatted(it))) }
                FlowRow {
                    TextButton(onClick = { cardId = card.id; edit = Edit.EDIT }) {
                        Text(stringResource(R.string.decks_edit))
                    }
                    TextButton(enabled = review == null, onClick = { cardId = card.id; edit = Edit.DELETE_CARD }) {
                        Text(stringResource(R.string.decks_delete))
                    }
                }
            }
        }
        edit?.let { mode ->
            val card = deck.cards.find { it.id == cardId }
            val deleting = mode == Edit.DELETE || mode == Edit.DELETE_CARD
            val metadata = mode == Edit.CREATE || mode == Edit.RENAME
            var first by rememberSaveable(mode) {
                mutableStateOf(when (mode) {
                    Edit.RENAME, Edit.DELETE -> deck.title
                    Edit.EDIT, Edit.DELETE_CARD -> card?.question.orEmpty()
                    else -> ""
                })
            }
            var second by rememberSaveable(mode) {
                mutableStateOf(when (mode) {
                    Edit.RENAME -> deck.topic
                    Edit.EDIT -> card?.answer.orEmpty()
                    else -> ""
                })
            }
            AlertDialog(onDismissRequest = { edit = null }, text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    error?.let { StudyError(it) }
                    if (deleting) Text(stringResource(R.string.decks_confirm, first))
                    else Fields(metadata, first, second, { first = it }, { second = it })
                }
            }, dismissButton = {
                TextButton(onClick = { edit = null }) { Text(stringResource(R.string.decks_cancel)) }
            }, confirmButton = {
                Button(enabled = !busy && (deleting || first.isNotBlank() && second.isNotBlank()), onClick = {
                    runAction {
                        when (mode) {
                            Edit.CREATE, Edit.RENAME -> selected = store.saveDeck(
                                session, deck.id.takeIf { mode == Edit.RENAME }, first, second,
                            )
                            Edit.ADD, Edit.EDIT -> store.saveCard(
                                session, deck.id, cardId.takeIf { mode == Edit.EDIT }, first, second,
                            )
                            Edit.DELETE -> store.remove(session, deck.id)
                            Edit.DELETE_CARD -> store.remove(session, deck.id, requireNotNull(cardId))
                        }
                    }
                }) { Text(stringResource(if (deleting) R.string.decks_delete else R.string.decks_save)) }
            })
        }
    }
}

@Composable
private fun Fields(
    metadata: Boolean, first: String, second: String, onFirst: (String) -> Unit, onSecond: (String) -> Unit,
) {
    OutlinedTextField(first, onFirst, Modifier.fillMaxWidth(), label = {
        Text(stringResource(if (metadata) R.string.decks_name else R.string.decks_front))
    })
    OutlinedTextField(second, onSecond, Modifier.fillMaxWidth(), label = {
        Text(stringResource(if (metadata) R.string.decks_topic else R.string.decks_answer))
    })
}

private fun formatted(time: Long) = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

@Composable
private fun StudyFace(
    card: StudyCard, left: Int, reviewing: Boolean, busy: Boolean, onOpen: (Citation) -> Unit,
    onNext: () -> Unit, onRate: (ReviewRating) -> Unit,
) {
    var flipped by rememberSaveable(card.id, card.dueAtMillis) { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.decks_left, left))
        Text(card.question, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        if (!flipped) Button(onClick = { flipped = true }) { Text(stringResource(R.string.decks_flip)) }
        else {
            Text(card.answer, style = MaterialTheme.typography.titleLarge)
            card.citations.forEach { CitationLink(it, onOpen) }
            if (reviewing) ReviewRating.entries.forEach { rating ->
                val label = when (rating) {
                    ReviewRating.AGAIN -> R.string.decks_again
                    ReviewRating.HARD -> R.string.decks_hard
                    ReviewRating.GOOD -> R.string.decks_good
                    ReviewRating.EASY -> R.string.decks_easy
                }
                val due = requireNotNull(card.rate(rating, System.currentTimeMillis()).dueAtMillis)
                OutlinedButton(enabled = !busy, onClick = { onRate(rating) }) {
                    Text(stringResource(R.string.decks_interval, stringResource(label), formatted(due)))
                }
            } else Button(onClick = onNext) {
                Text(stringResource(if (left == 1) R.string.decks_quiz else R.string.decks_next))
            }
        }
    }
}
