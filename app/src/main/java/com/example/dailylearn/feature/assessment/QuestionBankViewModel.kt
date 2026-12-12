package com.example.dailylearn.feature.assessment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class QuestionBankError { LOAD, SAVE, INVALID, VERSION_CONFLICT }

internal data class QuestionBankUiState(
    val questions: List<Question> = emptyList(),
    val editing: Question? = null,
    val draft: QuestionDraft? = null,
    val busy: Boolean = false,
    val error: QuestionBankError? = null,
)

internal class QuestionBankViewModel(private val repository: QuestionBankRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(QuestionBankUiState())
    val state = mutableState.asStateFlow()

    init {
        load()
    }

    fun load() {
        val current = state.value
        if (current.busy) return
        mutableState.value = current.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                mutableState.value = QuestionBankUiState(questions = repository.questions())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = current.copy(busy = false, error = QuestionBankError.LOAD)
            }
        }
    }

    fun edit(question: Question? = null) {
        val current = state.value
        if (!current.busy) {
            mutableState.value = current.copy(editing = question, draft = question?.draft ?: QuestionDraft(), error = null)
        }
    }

    fun change(update: (QuestionDraft) -> QuestionDraft) {
        val current = state.value
        val draft = current.draft ?: return
        if (!current.busy) {
            mutableState.value = current.copy(
                draft = update(draft),
                error = current.error?.takeIf { it == QuestionBankError.VERSION_CONFLICT },
            )
        }
    }

    fun closeEditor() {
        val current = state.value
        if (current.busy) return
        if (current.error == QuestionBankError.VERSION_CONFLICT) load()
        else mutableState.value = current.copy(editing = null, draft = null, error = null)
    }

    fun save() {
        val current = state.value
        val draft = current.draft ?: return
        if (current.busy || current.error == QuestionBankError.VERSION_CONFLICT) return
        if (!draft.isValid()) {
            mutableState.value = current.copy(error = QuestionBankError.INVALID)
            return
        }
        mutableState.value = current.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                val saved = repository.save(draft, current.editing)
                mutableState.value = QuestionBankUiState(
                    questions = if (current.editing == null) current.questions + saved
                    else current.questions.map { if (it.id == saved.id) saved else it },
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: QuestionVersionConflict) {
                mutableState.value = current.copy(busy = false, error = QuestionBankError.VERSION_CONFLICT)
            } catch (_: Exception) {
                mutableState.value = current.copy(busy = false, error = QuestionBankError.SAVE)
            }
        }
    }
}
