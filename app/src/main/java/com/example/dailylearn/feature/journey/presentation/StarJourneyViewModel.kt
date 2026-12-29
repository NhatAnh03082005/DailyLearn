package com.example.dailylearn.feature.journey.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.feature.journey.domain.StarJourney
import com.example.dailylearn.feature.journey.domain.StarJourneyProgress
import com.example.dailylearn.feature.journey.domain.StudyJourney
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

internal data class StarJourneyUiState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val progress: StarJourneyProgress = StarJourney.fromDates(emptyList()),
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class StarJourneyViewModel(private val journey: StudyJourney) : ViewModel() {
    private val retry = MutableStateFlow(0)
    val state: StateFlow<StarJourneyUiState> = retry.flatMapLatest {
        journey.observeDates()
            .map { StarJourneyUiState(loading = false, progress = StarJourney.fromDates(it)) }
            .onStart { emit(StarJourneyUiState()) }
            .catch { emit(StarJourneyUiState(loading = false, failed = true)) }
    // Clear cached private progress as soon as the screen stops observing it.
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(stopTimeoutMillis = 0, replayExpirationMillis = 0), StarJourneyUiState())

    fun retry() { retry.value++ }
}
