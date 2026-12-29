package com.example.dailylearn.feature.practice.presentation

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.practice.domain.Attempt
import com.example.dailylearn.feature.practice.domain.AttemptStore
import com.example.dailylearn.feature.practice.domain.Exam
import java.util.TimeZone
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class AttemptState(
    val active: Attempt? = null,
    val history: List<Attempt>? = null,
    val saving: Boolean = false,
    val failed: Boolean = false,
)

internal class AttemptViewModel(
    private val session: StudySession,
    private val store: AttemptStore,
) : ViewModel() {
    private val mutable = MutableStateFlow(AttemptState())
    val state = mutable.asStateFlow()
    private var ui by mutable::value
    private val writes = Mutex()
    private var ticker: Job? = null
    private var lastTick: Long? = null
    private var lastSave = 0L
    private var lastSaved: Attempt? = null
    private var leaving = false

    fun load() {
        ui = AttemptState()
        viewModelScope.launch {
            try {
                val history = writes.withLock { store.history(session) }
                if (ui.active == null) ui = AttemptState(history = history)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (ui.active == null) ui = AttemptState(failed = true)
            }
        }
    }

    fun start(exam: Exam, minutes: Int) {
        if (ui.active != null) return
        val duration = minutes.takeIf { it > 0 }?.times(60_000L)
        save(Attempt(UUID.randomUUID().toString(), exam, System.currentTimeMillis(), duration))
    }

    fun open(attempt: Attempt) {
        ui = AttemptState(active = attempt, history = ui.history)
    }

    fun leave(discard: Boolean = false, onSaved: () -> Unit) {
        if (leaving) return
        leaving = true
        pause()
        viewModelScope.launch {
            writes.withLock {
                leaving = false
                if (discard || !ui.failed || ui.active == null) {
                    ui = AttemptState()
                    lastSaved = null
                    onSaved()
                } else {
                    resume()
                }
            }
        }
    }

    fun retry() = ui.active?.let(::save) ?: load()

    private fun save(attempt: Attempt) {
        lastSave = SystemClock.elapsedRealtime()
        ui = ui.copy(active = attempt, saving = true, failed = false)
        lastSaved = attempt
        viewModelScope.launch {
            writes.withLock {
                try {
                    store.save(session, attempt)
                    if (lastSaved === attempt) ui = ui.copy(saving = false)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    if (lastSaved === attempt) ui = ui.copy(saving = false, failed = true)
                }
            }
        }
    }

    fun change(transform: (Attempt) -> Attempt) {
        if (leaving) return
        tick()
        val current = ui.active ?: return
        if (!current.submitted) save(transform(current))
    }

    fun submit() = change { it.submit(System.currentTimeMillis(), TimeZone.getDefault().id) }

    fun resume() {
        if (ui.active?.remainingMillis == null || ticker != null) return
        lastTick = SystemClock.elapsedRealtime()
        ticker = viewModelScope.launch {
            while (ui.active?.submitted == false) {
                delay(250)
                tick()
            }
        }
    }

    fun pause() {
        ticker?.cancel()
        ticker = null
        tick(force = true)
        lastTick = null
    }

    private fun tick(force: Boolean = false) {
        val previous = lastTick ?: return
        val now = SystemClock.elapsedRealtime()
        lastTick = now
        val active = ui.active ?: return
        if (active.submitted) return
        val next = active.elapse(now - previous, System.currentTimeMillis(), TimeZone.getDefault().id)
        if (next.submitted || force || (!ui.failed && now - lastSave >= 5_000)) {
            save(next)
        } else {
            ui = ui.copy(active = next)
        }
    }
}
