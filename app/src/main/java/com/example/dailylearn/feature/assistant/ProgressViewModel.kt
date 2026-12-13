package com.example.dailylearn.feature.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

internal data class ProgressUiState(
    val period: ProgressPeriod = ProgressPeriod.ALL,
    val summary: ProgressSummary = ProgressAnalytics.aggregateProgress(
        events = emptyList(),
        weeklyTarget = ProgressAnalytics.DEFAULT_WEEKLY_TARGET,
        period = ProgressPeriod.ALL,
        nowMillis = 0L,
    ),
    val recentEvents: List<LearningEvent> = emptyList(),
)

internal class ProgressViewModel(
    private val session: StudySession,
    private val repository: AssistantLearningEventRepository,
    externalSources: List<Flow<List<LearningEvent>>>,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val periodState = MutableStateFlow(ProgressPeriod.ALL)

    val state: StateFlow<ProgressUiState> = combine(
        repository.observeCombined(session, externalSources),
        repository.observeWeeklyGoal(session),
        periodState,
    ) { events, storedGoal, period ->
        val target = storedGoal ?: ProgressAnalytics.DEFAULT_WEEKLY_TARGET
        val summary = ProgressAnalytics.aggregateProgress(
            events = events,
            weeklyTarget = target,
            period = period,
            nowMillis = clock(),
        )
        ProgressUiState(
            period = period,
            summary = summary,
            recentEvents = events.take(15),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProgressUiState(),
    )

    fun selectPeriod(period: ProgressPeriod) {
        periodState.value = period
    }

    fun adjustWeeklyGoal(delta: Int) {
        val currentTarget = state.value.summary.goalTarget
        val next = (currentTarget + delta).coerceIn(1, 500)
        viewModelScope.launch {
            repository.updateWeeklyGoal(session, next, clock())
        }
    }

    fun recordSampleReview(topic: String) {
        viewModelScope.launch {
            val now = clock()
            val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            repository.record(
                session.userId,
                LearningEvent(
                    eventId = "f13-sample-${UUID.randomUUID()}",
                    workspaceId = session.workspaceId,
                    featureId = "F13",
                    occurredAt = formatter.format(Date(now)),
                    topic = topic,
                ),
            )
        }
    }
}
