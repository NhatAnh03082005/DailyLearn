package com.example.dailylearn.feature.streak

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal class StudyStreakViewModel(
    private val session: StudySession,
    private val repository: StudyStreakRepository,
    eventSources: List<Flow<List<LearningEvent>>> = emptyList(),
    todayProvider: () -> String = { StreakCalculator.localDateIso(System.currentTimeMillis()) },
) : ViewModel() {

    val status: StateFlow<StreakStatus> = repository
        .observeStatus(session.userId, todayProvider)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = StreakCalculator.calculateStreak(emptyList(), todayProvider()),
        )

    init {
        if (eventSources.isNotEmpty()) {
            viewModelScope.launch {
                combine(eventSources) { batches ->
                    batches.flatMap { it }
                }.collect { events ->
                    repository.syncFromLearningEvents(session.userId, events)
                }
            }
        }
    }

    fun recordEligibleActivity(featureId: String, answeredOrReviewedCount: Int) {
        if (!StreakCalculator.isEligibleStudyIgnition(featureId, answeredOrReviewedCount)) return
        viewModelScope.launch {
            repository.recordStudyDay(session.userId, featureId)
        }
    }
}
