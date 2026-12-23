package com.example.dailylearn.feature.assessment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

internal enum class QuizError { LOAD, SUBMIT, EVENT }

internal data class QuizUiState(
    val loading: Boolean = false,
    val submitting: Boolean = false,
    val draft: QuizDraft? = null,
    val currentIndex: Int = 0,
    val result: QuizAttempt? = null,
    val history: List<QuizAttempt> = emptyList(),
    val readyQuestions: List<Question> = emptyList(),
    val sample: Boolean = false,
    val error: QuizError? = null,
)

internal class QuizViewModel(
    private val bank: QuestionBankRepository,
    private val repository: QuizRepository,
    private val owner: StudySession,
    private val sampleQuestions: List<Question>,
    private val onQualifiedStudy: (suspend (Long) -> Unit)? = null,
    private val eventSink: LearningEventSink? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(QuizUiState())
    val state = mutableState.asStateFlow()
    val canPublishEvents = eventSink != null
    private var eventDelivery: Job? = null
    private val pendingAttempts = linkedMapOf<String, QuizAttempt>()

    init {
        load()
    }

    fun load() {
        val current = state.value
        if (current.loading || current.submitting) return
        mutableState.value = current.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val bankQuestions = bank.questions().take(2)
                val sample = bankQuestions.size < 2
                mutableState.value = QuizUiState(
                    history = repository.attempts(),
                    readyQuestions = if (sample) sampleQuestions else bankQuestions,
                    sample = sample,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = current.copy(loading = false, error = QuizError.LOAD)
            }
        }
    }

    fun start(sampleOnly: Boolean = false) {
        val current = state.value
        val questions = if (sampleOnly) sampleQuestions else current.readyQuestions
        if (current.loading || current.submitting || questions.isEmpty()) return
        val snapshots = questions.map { it.copy(draft = it.draft.copy(options = it.draft.options.toList())) }
        mutableState.value = current.copy(
            draft = QuizDraft(UUID.randomUUID().toString(), snapshots, sample = sampleOnly || current.sample),
            currentIndex = 0, result = null, error = null,
        )
    }

    fun show(attempt: QuizAttempt) {
        val current = state.value
        if (!current.submitting) {
            mutableState.value = current.copy(draft = null, result = attempt, error = null)
        }
    }

    fun move(offset: Int) {
        val current = state.value
        val draft = current.draft ?: return
        val target = current.currentIndex + offset
        if (!current.submitting && target in draft.questions.indices) {
            mutableState.value = current.copy(currentIndex = target)
        }
    }

    fun choose(option: Int) {
        val current = state.value
        val draft = current.draft ?: return
        if (current.submitting || option !in draft.questions[current.currentIndex].draft.options.indices) return
        val answers = draft.answers.toMutableList().apply { this[current.currentIndex] = option }
        mutableState.value = current.copy(draft = draft.copy(answers = answers), error = null)
    }

    fun submit() {
        val current = state.value
        val draft = current.draft ?: return
        if (current.submitting) return
        mutableState.value = current.copy(submitting = true, error = null)
        viewModelScope.launch {
            try {
                val attempt = repository.submit(draft)
                if (draft.answers.any { it != null }) {
                    try {
                        onQualifiedStudy?.invoke(attempt.submittedAtMillis)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // Streak sync failure must not block quiz submission result.
                    }
                }
                mutableState.value = current.copy(
                    draft = null,
                    result = attempt,
                    history = listOf(attempt) + state.value.history.filterNot { it.draft.id == draft.id },
                    submitting = false,
                    error = null,
                )
                retryEvent()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = current.copy(submitting = false, error = QuizError.SUBMIT)
            }
        }
    }

    fun retryEvent() {
        val attempt = state.value.result ?: return
        val sink = eventSink ?: return
        if (attempt.eventDelivered) return
        pendingAttempts.putIfAbsent(attempt.draft.id, attempt)
        if (eventDelivery?.isActive == true) return
        mutableState.value = state.value.copy(error = null)
        eventDelivery = viewModelScope.launch {
            while (pendingAttempts.isNotEmpty()) {
                val next = pendingAttempts.values.first()
                deliver(next, sink)
                pendingAttempts.remove(next.draft.id)
            }
        }
    }

    private suspend fun deliver(attempt: QuizAttempt, sink: LearningEventSink) {
        try {
            val event = learningEvent(
                attempt.eventId, owner.workspaceId, "F18", attempt.submittedAtMillis,
                attempt.draft.questions.first().draft.topic,
            )
            sink.publish(owner.userId, event)
            val delivered = repository.markEventDelivered(attempt.draft.id)
            val current = state.value
            mutableState.value = current.copy(
                result = if (current.result?.draft?.id == delivered.draft.id) delivered else current.result,
                history = current.history.map { if (it.draft.id == delivered.draft.id) delivered else it },
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            val current = state.value
            if (current.result?.draft?.id == attempt.draft.id) {
                mutableState.value = current.copy(error = QuizError.EVENT)
            }
        }
    }
}
