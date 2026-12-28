package com.example.dailylearn.feature.assessment

import com.example.dailylearn.core.model.LearningEvent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.Solution
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.data.StudyDataException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

internal data class SolveUiState(
    val question: String,
    val loading: Boolean = false,
    val error: ErrorCode? = null,
    val solution: Solution? = null,
    val eventPending: Boolean = false,
    val hint: String? = null,
    val hintFailed: Boolean = false,
)

internal class SolveViewModel(
    private val initial: SolveRequest,
    private val solve: suspend (SolveRequest) -> Solution,
    private val eventSink: LearningEventSink? = null,
    private val userId: String? = null,
    private val eventOutbox: SolveEventOutbox? = null,
    private val loadHint: (suspend (SolveRequest) -> String)? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SolveUiState(initial.question))
    val state = mutableState.asStateFlow()
    private var request: Job? = null
    private var delivery: Job? = null
    private val pendingEvents = linkedMapOf<String, LearningEvent>()
    private var drainAgain = false

    init {
        if (eventOutbox != null) retryEvent()
    }

    fun edit(question: String) {
        if (question == state.value.question) return
        request?.cancel()
        mutableState.value = SolveUiState(question, eventPending = state.value.eventPending)
    }

    fun cancel() {
        request?.cancel()
        mutableState.value = state.value.copy(loading = false)
    }

    fun submit() {
        val current = state.value
        if (current.loading || current.solution != null) return
        val exercise = exercise(current) ?: return
        mutableState.value = current.copy(loading = true, error = null, solution = null)
        request = viewModelScope.launch {
            try {
                val solution = solve(exercise)
                ensureActive()
                if (eventSink != null && userId != null) {
                    val event = learningEvent(
                        UUID.randomUUID().toString(), initial.workspaceId, "F20",
                        System.currentTimeMillis(), "text-solve",
                    )
                    try {
                        if (eventOutbox != null) eventOutbox.enqueue(event)
                        else pendingEvents[event.eventId] = event
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        pendingEvents[event.eventId] = event
                    }
                }
                ensureActive()
                mutableState.value = state.value.copy(
                    loading = false, solution = solution,
                    eventPending = eventSink != null && userId != null,
                )
                retryEvent()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                ensureActive()
                mutableState.value = state.value.copy(
                    loading = false, error = (failure as? StudyDataException)?.code ?: ErrorCode.UNAVAILABLE,
                )
            }
        }
    }

    fun requestHint() {
        val provider = loadHint ?: return
        val current = state.value
        if (current.loading || current.hint != null || current.solution != null) return
        val exercise = exercise(current) ?: return
        mutableState.value = current.copy(loading = true, error = null, hintFailed = false)
        request = viewModelScope.launch {
            try {
                val hint = provider(exercise)
                ensureActive()
                mutableState.value = state.value.copy(loading = false, hint = hint)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                ensureActive()
                mutableState.value = state.value.copy(loading = false, hintFailed = true,
                    error = (failure as? StudyDataException)?.code ?: ErrorCode.UNAVAILABLE)
            }
        }
    }

    private fun exercise(current: SolveUiState): SolveRequest? {
        val question = current.question.trim()
        if (question.isEmpty() || question.codePointCount(0, question.length) > 4_000) {
            mutableState.value = current.copy(error = ErrorCode.INVALID_INPUT)
            return null
        }
        return initial.copy(question = question)
    }

    fun retryEvent() {
        val sink = eventSink ?: return
        val owner = userId ?: return
        if (delivery?.isActive == true) {
            drainAgain = true
            return
        }
        delivery = viewModelScope.launch {
            try {
                do {
                    drainAgain = false
                    val stored = eventOutbox?.pending().orEmpty()
                    val events = (stored + pendingEvents.values).distinctBy(LearningEvent::eventId)
                    for (event in events) {
                        if (event.eventId in pendingEvents) eventOutbox?.enqueue(event)
                        sink.publish(owner, event)
                        eventOutbox?.acknowledge(event.eventId)
                        pendingEvents.remove(event.eventId)
                    }
                } while (drainAgain || pendingEvents.isNotEmpty())
                mutableState.value = state.value.copy(eventPending = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = state.value.copy(eventPending = true)
            }
        }
    }
}
