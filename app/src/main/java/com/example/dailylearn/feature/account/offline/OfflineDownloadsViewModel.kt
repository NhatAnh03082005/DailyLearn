package com.example.dailylearn.feature.account.offline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.data.OfflineDocumentEntity
import com.example.dailylearn.feature.account.data.OfflineStatus
import com.example.dailylearn.feature.account.firebase.toErrorCode
import com.example.dailylearn.feature.account.library.LibraryDocument
import com.example.dailylearn.feature.account.library.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class OfflineItem(
    val entry: OfflineDocumentEntity,
    /** Newer version in the library of the active workspace, if there is one. */
    val latest: LibraryDocument?,
    val isInActiveWorkspace: Boolean,
) {
    val hasUpdate: Boolean
        get() = latest != null && !latest.isDeleted && latest.metadata.documentVersion > entry.documentVersion
    val isSourceRemoved: Boolean get() = isInActiveWorkspace && (latest == null || latest.isDeleted)
}

internal data class OfflineGroup(
    val workspaceId: String,
    val workspaceName: String,
    val items: List<OfflineItem>,
) {
    val totalBytes: Long get() = items.filter { it.entry.status == OfflineStatus.READY }.sumOf { it.entry.fileSizeBytes }
}

internal data class OfflineDownloadsUiState(
    val isLoading: Boolean = true,
    val groups: List<OfflineGroup> = emptyList(),
    val error: ErrorCode? = null,
    val isWorking: Boolean = false,
) {
    val totalBytes: Long get() = groups.sumOf { it.totalBytes }
}

internal class OfflineDownloadsViewModel(
    private val session: StudySession,
    private val offline: OfflineStore,
    private val library: LibraryRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(OfflineDownloadsUiState())
    val state = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                offline.observeAll(session.userId),
                // The library list is optional here: offline copies stay manageable without a connection.
                library.observeDocuments(session).onStart { emit(emptyList()) }.catch { emit(emptyList()) },
            ) { entries, documents ->
                val latest = documents.associateBy { it.documentId }
                entries.groupBy { it.workspaceId }.map { (workspaceId, items) ->
                    val active = workspaceId == session.workspaceId
                    OfflineGroup(
                        workspaceId = workspaceId,
                        workspaceName = if (active) session.workspaceName else items.first().workspaceName,
                        items = items.map { OfflineItem(it, if (active) latest[it.documentId] else null, active) },
                    )
                }.sortedWith(compareByDescending<OfflineGroup> { it.workspaceId == session.workspaceId }.thenBy { it.workspaceName })
            }.catch { failure ->
                if (failure is CancellationException) throw failure
                mutableState.update { it.copy(isLoading = false, error = failure.toErrorCode()) }
            }.collect { groups -> mutableState.update { it.copy(isLoading = false, groups = groups) } }
        }
    }

    fun onRemove(item: OfflineItem) = work { offline.remove(item.entry) }

    fun onRetry(item: OfflineItem) = work { offline.retry(item.entry) }

    fun onUpdate(item: OfflineItem) {
        val latest = item.latest ?: return
        work { offline.download(session, latest.metadata) }
    }

    private fun work(block: suspend () -> Unit) {
        mutableState.update { it.copy(isWorking = true, error = null) }
        viewModelScope.launch {
            try {
                block()
                mutableState.update { it.copy(isWorking = false) }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (failure: Exception) {
                mutableState.update { it.copy(isWorking = false, error = failure.toErrorCode()) }
            }
        }
    }
}
