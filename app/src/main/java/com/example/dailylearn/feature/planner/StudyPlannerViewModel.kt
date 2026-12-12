package com.example.dailylearn.feature.planner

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
    val loading: Boolean = true,
    val saving: Boolean = false,
    val loadFailed: Boolean = false,
    val saveFailed: Boolean = false,
) {
    val canWrite: Boolean get() = !loading && !saving && !loadFailed
    val canAdd: Boolean get() = canWrite && title.isNotBlank() && dateUtcMillis != null
}

internal class StudyPlannerViewModel(
    private val dao: StudyTaskDao,
    private val session: StudySession,
) : ViewModel() {
    private val mutableState = MutableStateFlow(StudyPlannerState())
    val state = mutableState.asStateFlow()
    private var observation: Job? = null

    init {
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

    fun addTask() {
        val draft = state.value
        val date = draft.dateUtcMillis ?: return
        if (!draft.canAdd) return
        write {
            dao.insert(StudyTask(session.userId, session.workspaceId, draft.title.trim(), date))
            mutableState.update { it.copy(title = "", dateUtcMillis = null) }
        }
    }

    fun completeTask(taskId: Long) = write {
        check(dao.markComplete(taskId, session.userId, session.workspaceId) == 1)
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
