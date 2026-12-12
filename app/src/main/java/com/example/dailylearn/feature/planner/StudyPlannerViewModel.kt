package com.example.dailylearn.feature.planner

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class StudyPlannerState(
    val tasks: List<StudyTask> = emptyList(),
    val title: String = "",
    val dateUtcMillis: Long? = null,
    val deadlineUtcMillis: Long? = null,
    val priority: Int = 1,
    val duration: String = "30",
    val loading: Boolean = true,
    val saving: Boolean = false,
    val loadFailed: Boolean = false,
    val saveFailed: Boolean = false,
) {
    val canWrite: Boolean get() = !loading && !saving && !loadFailed
    val canAdd: Boolean get() = canWrite && title.isNotBlank() && dateUtcMillis != null &&
        duration.toIntOrNull()?.let { it in 1..1440 } == true &&
        (deadlineUtcMillis == null || dateUtcMillis <= deadlineUtcMillis)
}

internal class StudyPlannerViewModel(
    private val dao: StudyTaskDao,
    private val session: StudySession,
    context: Context,
) : ViewModel() {
    private val appContext = context.applicationContext
    private val mutableState = MutableStateFlow(StudyPlannerState())
    val state = mutableState.asStateFlow()
    private var observation: Job? = null

    init {
        PlannerReminders.initialize(appContext)
        viewModelScope.launch {
            try {
                PlannerReminders.reconcile(appContext)
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                mutableState.update { it.copy(saveFailed = true) }
            }
        }
        load()
    }

    fun load() {
        if (observation?.isActive == true) return
        mutableState.update { it.copy(loading = true, loadFailed = false) }
        observation = viewModelScope.launch {
            try {
                dao.observeTasks(session.userId, session.workspaceId).collect { tasks ->
                    mutableState.update { it.copy(tasks = tasks, loading = false) }
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                mutableState.update { it.copy(loading = false, loadFailed = true) }
            }
        }
    }

    fun setTitle(title: String) {
        mutableState.update { it.copy(title = title) }
    }

    fun setDate(dateUtcMillis: Long) {
        mutableState.update { it.copy(dateUtcMillis = dateUtcMillis) }
    }

    fun setDeadline(dateUtcMillis: Long?) {
        mutableState.update { it.copy(deadlineUtcMillis = dateUtcMillis) }
    }

    fun setPriority(priority: Int) {
        mutableState.update { it.copy(priority = priority) }
    }

    fun setDuration(duration: String) {
        if (duration.length <= 4 && duration.all(Char::isDigit)) {
            mutableState.update { it.copy(duration = duration) }
        }
    }

    fun addTask() {
        val draft = state.value
        val date = draft.dateUtcMillis ?: return
        if (!draft.canAdd) return
        write {
            dao.insert(
                StudyTask(
                    session.userId, session.workspaceId, draft.title.trim(), date,
                    priority = draft.priority,
                    durationMinutes = draft.duration.toInt(),
                    deadlineUtcMillis = draft.deadlineUtcMillis,
                )
            )
            mutableState.update {
                it.copy(title = "", dateUtcMillis = null, deadlineUtcMillis = null, priority = 1, duration = "30")
            }
        }
    }

    fun completeTask(taskId: Long) = write {
        check(dao.markComplete(taskId, session.userId, session.workspaceId) == 1)
        dao.getTask(taskId, session.userId, session.workspaceId)?.let {
            PlannerReminders.schedule(appContext, it, replace = true, dismissNotification = true)
        }
    }

    fun rescheduleTask(taskId: Long, dateUtcMillis: Long) = write {
        check(dao.reschedule(taskId, session.userId, session.workspaceId, dateUtcMillis) == 1)
        dao.getTask(taskId, session.userId, session.workspaceId)?.let {
            PlannerReminders.schedule(appContext, it, replace = true, dismissNotification = true)
        }
    }

    fun setReminder(taskId: Long, enabled: Boolean) = write {
        check(dao.setReminder(taskId, session.userId, session.workspaceId, enabled) == 1)
        dao.getTask(taskId, session.userId, session.workspaceId)?.let {
            PlannerReminders.schedule(appContext, it, replace = true, dismissNotification = true)
        }
    }

    private fun write(action: suspend () -> Unit) {
        if (!state.value.canWrite) return
        mutableState.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            try {
                action()
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                mutableState.update { it.copy(saveFailed = true) }
            } finally {
                mutableState.update { it.copy(saving = false) }
            }
        }
    }
}
