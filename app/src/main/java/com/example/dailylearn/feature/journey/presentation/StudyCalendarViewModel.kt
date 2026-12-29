package com.example.dailylearn.feature.journey.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.feature.journey.domain.CalendarMonth
import com.example.dailylearn.feature.journey.domain.StudyActivity
import com.example.dailylearn.feature.journey.domain.StudyDayCalculator
import com.example.dailylearn.feature.journey.domain.StudyDayStatus
import com.example.dailylearn.feature.journey.domain.StudyJourney
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

internal data class CalendarUiState(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val dates: List<String> = emptyList(),
    val activities: List<StudyActivity> = emptyList(),
    val selectedDate: String,
    val today: String,
    val month: CalendarMonth,
    val status: StudyDayStatus = StudyDayStatus(false, 0, 0),
)

private data class CalendarParameters(
    val date: String,
    val month: CalendarMonth,
    val today: String,
    val revision: Int,
)

internal fun localToday(): String {
    val now = Calendar.getInstance()
    return String.format(Locale.ROOT, "%04d-%02d-%02d", now.get(Calendar.YEAR),
        now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class StudyCalendarViewModel(private val journey: StudyJourney, private val clock: () -> String = ::localToday) : ViewModel() {
    private val today = MutableStateFlow(clock())
    private val selected = MutableStateFlow(today.value)
    private val month = MutableStateFlow(monthOf(today.value))
    private val retry = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            while (isActive) {
                delay(60_000)
                refreshToday()
            }
        }
    }

    val state: StateFlow<CalendarUiState> = combine(selected, month, today, retry) { date, displayed, current, revision ->
        CalendarParameters(date, displayed, current, revision)
    }.flatMapLatest { params ->
        combine(journey.observeDates(), journey.observeActivities(params.date)) { dates, activities ->
            CalendarUiState(false, false, dates, activities, params.date, params.today, params.month,
                StudyDayCalculator.calculate(dates, params.today))
        }.onStart { emit(CalendarUiState(selectedDate = params.date, today = params.today, month = params.month)) }
            .catch { emit(CalendarUiState(loading = false, failed = true, selectedDate = params.date,
                today = params.today, month = params.month)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000),
        CalendarUiState(selectedDate = selected.value, today = today.value, month = month.value))

    fun select(date: String) { selected.value = date }
    fun move(offset: Int) { month.value = month.value.move(offset) }
    fun goToday() { refreshToday(); selected.value = today.value; month.value = monthOf(today.value) }
    fun refreshToday() { today.value = clock() }
    fun retry() { retry.value++ }

    private fun monthOf(date: String) = CalendarMonth(date.substring(0, 4).toInt(), date.substring(5, 7).toInt())
}
