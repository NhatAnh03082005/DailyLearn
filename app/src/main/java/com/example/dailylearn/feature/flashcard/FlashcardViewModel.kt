package com.example.dailylearn.feature.flashcard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.feature.flashcard.data.FlashcardRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface FlashcardUiState {
    data object Loading : FlashcardUiState
    data class Ready(val cards: List<Flashcard>) : FlashcardUiState
    data object LoadFailed : FlashcardUiState
}

internal enum class FlashcardEditorError { MISSING_CONTENT, SAVE_FAILED }

internal data class FlashcardEditorState(
    val cardId: String? = null,
    val question: String = "",
    val answer: String = "",
    val isSaving: Boolean = false,
    val error: FlashcardEditorError? = null,
)

internal class FlashcardViewModel(
    private val repository: FlashcardRepository,
    val deck: FlashcardDeck,
    private val sampleCards: List<Flashcard>,
) : ViewModel() {
    private val mutableState = MutableStateFlow<FlashcardUiState>(FlashcardUiState.Loading)
    val state = mutableState.asStateFlow()
    private val mutableEditor = MutableStateFlow<FlashcardEditorState?>(null)
    val editor = mutableEditor.asStateFlow()

    init {
        observeDeck()
    }

    fun retryLoad() {
        if (mutableState.compareAndSet(FlashcardUiState.LoadFailed, FlashcardUiState.Loading)) {
            observeDeck()
        }
    }

    private fun observeDeck() = viewModelScope.launch {
        try {
            repository.initializeDeck(deck, sampleCards)
            repository.observeCards(deck).collect { mutableState.value = FlashcardUiState.Ready(it) }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            mutableState.value = FlashcardUiState.LoadFailed
        }
    }

    fun addCard() {
        mutableEditor.value = FlashcardEditorState()
    }

    fun editCard(card: Flashcard) {
        mutableEditor.value = FlashcardEditorState(card.cardId, card.question, card.answer)
    }

    fun changeQuestion(value: String) {
        val draft = editableCard() ?: return
        mutableEditor.value = draft.copy(question = value, error = null)
    }

    fun changeAnswer(value: String) {
        val draft = editableCard() ?: return
        mutableEditor.value = draft.copy(answer = value, error = null)
    }

    fun closeEditor() {
        if (editableCard() != null) mutableEditor.value = null
    }

    fun saveCard() {
        val draft = editableCard() ?: return
        if (draft.question.isBlank() || draft.answer.isBlank()) {
            mutableEditor.value = draft.copy(error = FlashcardEditorError.MISSING_CONTENT)
            return
        }

        mutableEditor.value = draft.copy(isSaving = true, error = null)
        viewModelScope.launch {
            try {
                repository.saveCard(deck, draft.cardId, draft.question, draft.answer)
                mutableEditor.value = null
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                mutableEditor.value = draft.copy(error = FlashcardEditorError.SAVE_FAILED)
            }
        }
    }

    private fun editableCard() = mutableEditor.value?.takeUnless { it.isSaving }
}
