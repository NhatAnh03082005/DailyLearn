package com.example.dailylearn.feature.account.reader.presentation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.FlashcardDraft
import com.example.dailylearn.core.domain.repository.FlashcardDraftBatch
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.account.reader.domain.DocumentAnswerEvent
import com.example.dailylearn.feature.account.reader.domain.DocumentAnswerMode
import com.example.dailylearn.feature.account.reader.domain.DocumentAnswerRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class DocumentAnswerState(
    val question: String = "",
    val mode: DocumentAnswerMode = DocumentAnswerMode.ANSWER,
    val answer: String = "",
    val running: Boolean = false,
    val stopped: Boolean = false,
    val error: ErrorCode? = null,
    val sources: DocumentAnswerEvent.Done? = null,
    val flashcards: FlashcardDraftBatch? = null,
)

internal class DocumentAnswerViewModel(
    repository: DocumentAnswerRepository,
    initialQuestion: String,
    private val onReviewDrafts: (suspend (FlashcardDraftBatch) -> Unit)? = null,
) : ViewModel() {
    private val remote = repository
    private val mutableState = MutableStateFlow(DocumentAnswerState(question = initialQuestion))
    val state = mutableState.asStateFlow()
    private var active: Job? = null
    val canSendDrafts: Boolean get() = onReviewDrafts != null

    fun edit(question: String) { mutableState.update { it.copy(question = question) } }

    fun select(mode: DocumentAnswerMode) { mutableState.update { it.copy(mode = mode) } }

    fun submit() {
        val previous = state.value
        if (previous.running || (previous.mode == DocumentAnswerMode.ANSWER && previous.question.isBlank())) return
        if (previous.question.codePointCount(0, previous.question.length) > 4_000) {
            mutableState.update { it.copy(error = ErrorCode.INVALID_INPUT) }
            return
        }
        mutableState.update { it.copy(answer = "", sources = null, running = true, stopped = false, error = null) }
        active = viewModelScope.launch {
            try {
                remote.answer(previous.question.trim(), previous.mode).collect { event ->
                    when (event) {
                        is DocumentAnswerEvent.Delta -> mutableState.update { it.copy(answer = it.answer + event.text) }
                        is DocumentAnswerEvent.Done -> mutableState.update { it.copy(sources = event) }
                    }
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (error: StudyDataException) {
                mutableState.update { it.copy(answer = "", sources = null, error = error.code) }
            } catch (_: Exception) {
                mutableState.update { it.copy(answer = "", sources = null, error = ErrorCode.UNAVAILABLE) }
            } finally {
                mutableState.update { it.copy(running = false) }
            }
        }
    }

    fun stop() {
        if (!state.value.running) return
        active?.cancel()
        mutableState.update { it.copy(stopped = true) }
    }

    fun generateDrafts() {
        val current = state.value
        if (current.running) return
        mutableState.update { it.copy(running = true, error = null, stopped = false) }
        active = viewModelScope.launch {
            try {
                val drafts = remote.flashcardDrafts(current.question.trim())
                mutableState.update { it.copy(flashcards = drafts) }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (error: StudyDataException) {
                mutableState.update { it.copy(error = error.code) }
            } catch (_: Exception) {
                mutableState.update { it.copy(error = ErrorCode.UNAVAILABLE) }
            } finally {
                mutableState.update { it.copy(running = false) }
            }
        }
    }

    fun editDraft(draft: FlashcardDraft) {
        mutableState.update { state ->
            val batch = state.flashcards ?: return@update state
            state.copy(flashcards = batch.copy(drafts = batch.drafts.map { if (it.draftId == draft.draftId) draft else it }))
        }
    }

    fun sendDraftsToReview() {
        val current = state.value
        val batch = current.flashcards ?: return
        val send = onReviewDrafts ?: return
        if (current.running) return
        if (batch.drafts.any { it.question.isBlank() || it.answer.isBlank() }) {
            mutableState.update { it.copy(error = ErrorCode.INVALID_INPUT) }
            return
        }
        mutableState.update { it.copy(running = true, error = null, stopped = false) }
        active = viewModelScope.launch {
            try {
                send(batch)
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (error: StudyDataException) {
                mutableState.update { it.copy(error = error.code) }
            } catch (_: Exception) {
                mutableState.update { it.copy(error = ErrorCode.UNAVAILABLE) }
            } finally {
                mutableState.update { it.copy(running = false) }
            }
        }
    }
}

@Composable
internal fun DocumentAnswerScreen(model: DocumentAnswerViewModel, onCitation: (Citation) -> Unit, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    var consent by rememberSaveable { mutableStateOf(false) }
    FeatureScreen(stringResource(R.string.reader_document_ai), onBack) {
        Row {
            FilterChip(selected = state.mode == DocumentAnswerMode.ANSWER, enabled = !state.running,
                onClick = { model.select(DocumentAnswerMode.ANSWER) },
                label = { Text(stringResource(R.string.reader_document_question)) })
            FilterChip(selected = state.mode == DocumentAnswerMode.SUMMARY, enabled = !state.running,
                onClick = { model.select(DocumentAnswerMode.SUMMARY) },
                label = { Text(stringResource(R.string.reader_document_summary)) })
        }
        if (state.mode == DocumentAnswerMode.ANSWER) {
            OutlinedTextField(value = state.question, onValueChange = model::edit, enabled = !state.running,
                label = { Text(stringResource(R.string.reader_document_question)) }, modifier = Modifier.fillMaxWidth())
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = consent, onCheckedChange = { consent = it }, enabled = !state.running)
            Text(stringResource(R.string.reader_document_provider_consent))
        }
        if (state.running) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Button(onClick = model::stop) { Text(stringResource(R.string.assessment_cancel)) }
        } else {
            Button(onClick = model::submit, enabled = consent &&
                (state.mode == DocumentAnswerMode.SUMMARY || state.question.isNotBlank())) {
                Text(stringResource(R.string.reader_document_send))
            }
            Button(onClick = model::generateDrafts, enabled = consent) {
                Text(stringResource(R.string.reader_document_flashcards))
            }
        }
        if (state.stopped) Text(stringResource(R.string.reader_document_stopped))
        state.error?.let { StudyError(it) }
        if (state.answer.isNotBlank()) SelectionContainer { Text(state.answer) }
        state.sources?.let { result ->
            if (result.missingPages > 0) {
                Text(stringResource(R.string.reader_document_partial, result.missingPages, result.providedPages.joinToString()))
            }
            result.citations.forEach { citation -> CitationLink(citation, onCitation) }
        }
        val cards = state.flashcards?.drafts.orEmpty()
        if (cards.isNotEmpty()) Text(stringResource(R.string.reader_document_draft_review))
        cards.forEachIndexed { index, draft ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(stringResource(R.string.reader_document_draft_number, index + 1))
                    OutlinedTextField(value = draft.question, onValueChange = { model.editDraft(draft.copy(question = it)) },
                        enabled = !state.running,
                        label = { Text(stringResource(R.string.reader_document_draft_question)) },
                        modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draft.answer, onValueChange = { model.editDraft(draft.copy(answer = it)) },
                        enabled = !state.running,
                        label = { Text(stringResource(R.string.reader_document_draft_answer)) },
                        modifier = Modifier.fillMaxWidth())
                    draft.citations.forEach { CitationLink(it, onCitation) }
                }
            }
        }
        if (cards.isNotEmpty() && model.canSendDrafts) {
            Button(onClick = model::sendDraftsToReview, enabled = !state.running) {
                Text(stringResource(R.string.reader_document_send_for_review))
            }
        }
    }
}
