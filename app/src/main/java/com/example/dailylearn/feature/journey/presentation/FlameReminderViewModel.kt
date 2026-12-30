package com.example.dailylearn.feature.journey.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.feature.journey.domain.FlameReminderSettings
import com.example.dailylearn.feature.journey.domain.FlameReminderSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal data class FlameReminderUiState(
    val settings: FlameReminderSettings = FlameReminderSettings(),
    val loading: Boolean = true,
    val failed: Boolean = false,
    val saving: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class FlameReminderViewModel(private val repository: FlameReminderSettingsRepository) : ViewModel() {
    private val revision = MutableStateFlow(0)
    private val error = MutableStateFlow(false)
    private val saving = MutableStateFlow(false)
    private val stored = revision.flatMapLatest {
        repository.observe().map { FlameReminderUiState(settings = it, loading = false) }
            .onStart { emit(FlameReminderUiState()) }
            .catch { emit(FlameReminderUiState(loading = false, failed = true)) }
    }
    val state: StateFlow<FlameReminderUiState> = combine(stored, error, saving) { snapshot, failed, pending ->
        snapshot.copy(failed = snapshot.failed || failed, saving = pending)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0, 0), FlameReminderUiState())

    fun retry() { error.value = false; revision.value++ }
    fun setEnabled(value: Boolean) = write { repository.setEnabled(value) }
    fun setTime(hour: Int, minute: Int) = write { repository.setTime(hour, minute) }
    private fun write(block: suspend () -> Unit) {
        if (saving.value) return
        saving.value = true
        error.value = false
        viewModelScope.launch {
            try { block() } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { error.value = true }
            finally { saving.value = false }
        }
    }
}
