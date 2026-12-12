package com.example.dailylearn.feature.flashcard

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.feature.flashcard.data.FlashcardRepository
import com.example.dailylearn.feature.flashcard.data.FlashcardPdfExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal sealed interface FlashcardUiState {
    data object Loading : FlashcardUiState
    data class Ready(
        val cards: List<Flashcard>,
        val progressByCardId: Map<String, ReviewProgress>,
    ) : FlashcardUiState
    data object LoadFailed : FlashcardUiState
}

internal enum class FlashcardEditorError { MISSING_CONTENT, SAVE_FAILED }

internal enum class FlashcardExportStatus { IDLE, CHOOSING_LOCATION, EXPORTING, SAVED, FAILED }

internal enum class ReviewSubmissionStatus { SAVING, SAVED, FAILED }

internal data class ReviewSubmission(val eventId: String, val status: ReviewSubmissionStatus)

internal data class FlashcardEditorState(
    val cardId: String? = null,
    val question: String = "",
    val answer: String = "",
    val isSaving: Boolean = false,
    val error: FlashcardEditorError? = null,
)

internal class FlashcardViewModel(
    private val repository: FlashcardRepository,
    private val pdfExporter: FlashcardPdfExporter,
    val deck: FlashcardDeck,
    private val sampleCards: List<Flashcard>,
) : ViewModel() {
    private val mutableState = MutableStateFlow<FlashcardUiState>(FlashcardUiState.Loading)
    val state = mutableState.asStateFlow()
    private val mutableEditor = MutableStateFlow<FlashcardEditorState?>(null)
    val editor = mutableEditor.asStateFlow()
    private val mutableAddedCardId = MutableStateFlow<String?>(null)
    val addedCardId = mutableAddedCardId.asStateFlow()
    private val mutableReviewSubmission = MutableStateFlow<ReviewSubmission?>(null)
    val reviewSubmission = mutableReviewSubmission.asStateFlow()
    private val mutableExportStatus = MutableStateFlow(FlashcardExportStatus.IDLE)
    val exportStatus = mutableExportStatus.asStateFlow()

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
            combine(repository.observeCards(deck), repository.observeReviewProgress(deck)) { cards, progress ->
                FlashcardUiState.Ready(cards, progress)
            }.collect { mutableState.value = it }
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
                val savedCardId = repository.saveCard(deck, draft.cardId, draft.question, draft.answer)
                if (draft.cardId == null) mutableAddedCardId.value = savedCardId
                mutableEditor.value = null
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                mutableEditor.value = draft.copy(error = FlashcardEditorError.SAVE_FAILED)
            }
        }
    }

    fun onAddedCardShown(cardId: String) {
        mutableAddedCardId.compareAndSet(cardId, null)
    }

    fun rateCard(cardId: String, eventId: String, rating: ReviewRating) {
        val previous = mutableReviewSubmission.value
        if (previous?.status == ReviewSubmissionStatus.SAVING ||
            previous == ReviewSubmission(eventId, ReviewSubmissionStatus.SAVED)
        ) {
            return
        }
        mutableReviewSubmission.value = ReviewSubmission(eventId, ReviewSubmissionStatus.SAVING)

        viewModelScope.launch {
            try {
                repository.recordReview(deck, cardId, eventId, rating, System.currentTimeMillis())
                mutableReviewSubmission.value = ReviewSubmission(eventId, ReviewSubmissionStatus.SAVED)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                mutableReviewSubmission.value = ReviewSubmission(eventId, ReviewSubmissionStatus.FAILED)
            }
        }
    }

    fun choosePdfDestination(): Boolean {
        when (mutableExportStatus.value) {
            FlashcardExportStatus.CHOOSING_LOCATION, FlashcardExportStatus.EXPORTING -> return false
            else -> Unit
        }
        mutableExportStatus.value = FlashcardExportStatus.CHOOSING_LOCATION
        return true
    }

    fun onPdfPickerUnavailable() {
        mutableExportStatus.value = FlashcardExportStatus.FAILED
    }

    fun exportPdf(destination: Uri?, answerLabel: String) {
        if (mutableExportStatus.value == FlashcardExportStatus.EXPORTING) return
        if (destination == null) {
            mutableExportStatus.value = FlashcardExportStatus.IDLE
            return
        }
        mutableExportStatus.value = FlashcardExportStatus.EXPORTING
        viewModelScope.launch {
            try {
                val cards = repository.observeCards(deck).first()
                pdfExporter.export(destination, deck.title, cards, answerLabel)
                mutableExportStatus.value = FlashcardExportStatus.SAVED
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                mutableExportStatus.value = FlashcardExportStatus.FAILED
            }
        }
    }

    private fun editableCard() = mutableEditor.value?.takeUnless { it.isSaving }
}
