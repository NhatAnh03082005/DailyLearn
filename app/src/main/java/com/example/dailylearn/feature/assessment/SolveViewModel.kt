package com.example.dailylearn.feature.assessment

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
)

internal class SolveViewModel(
    private val initial: SolveRequest,
    private val solve: suspend (SolveRequest) -> Solution,
    private val eventSink: LearningEventSink? = null,
    private val userId: String? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SolveUiState(initial.question))
    val state = mutableState.asStateFlow()
    private var request: Job? = null
    private var delivery: Job? = null
    private val pendingEvents = ArrayDeque<LearningEvent>()

    fun edit(question: String) {
        if (question == state.value.question) return
        request?.cancel()
        mutableState.value = SolveUiState(question, eventPending = pendingEvents.isNotEmpty())
    }

    fun cancel() {
        request?.cancel()
        mutableState.value = state.value.copy(loading = false)
    }

    fun submit() {
        val current = state.value
        if (current.loading || current.solution != null) return
        val question = current.question.trim()
        if (question.isEmpty() || question.codePointCount(0, question.length) > 4_000) {
            mutableState.value = current.copy(error = ErrorCode.INVALID_INPUT)
            return
        }
        mutableState.value = current.copy(loading = true, error = null, solution = null)
        request = viewModelScope.launch {
            try {
                val solution = solve(initial.copy(question = question))
                ensureActive()
                if (eventSink != null && userId != null) {
                    pendingEvents.addLast(
                        learningEvent(
                            UUID.randomUUID().toString(), initial.workspaceId, "F20",
                            System.currentTimeMillis(), "text-solve",
                        ),
                    )
                }
                mutableState.value = state.value.copy(
                    loading = false, solution = solution, eventPending = pendingEvents.isNotEmpty(),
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

    fun retryEvent() {
        if (pendingEvents.isEmpty()) return
        val sink = eventSink ?: return
        val owner = userId ?: return
        if (delivery?.isActive == true) return
        delivery = viewModelScope.launch {
            try {
                while (pendingEvents.isNotEmpty()) {
                    sink.publish(owner, pendingEvents.first())
                    pendingEvents.removeFirst()
                }
                mutableState.value = state.value.copy(eventPending = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = state.value.copy(eventPending = true)
            }
        }
    }
}
