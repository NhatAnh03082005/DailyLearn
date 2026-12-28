package com.example.dailylearn.feature.account.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.data.NameError
import com.example.dailylearn.feature.account.data.OfflineDocumentEntity
import com.example.dailylearn.feature.account.firebase.toErrorCode
import com.example.dailylearn.feature.account.library.domain.PrivateLibraryIndex
import com.example.dailylearn.feature.account.offline.OfflineStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal fun interface FileImporter {
    suspend fun import(uri: Uri): ImportedFile
}

internal enum class LibraryMessage { UPLOAD_QUEUED, FOLDER_SAVED, MOVED_TO_TRASH, RESTORED, DELETED, DOWNLOAD_STARTED }

internal data class FolderDraft(val folderId: String?, val name: String, val error: NameError? = null)

internal data class LibraryUiState(
    val isLoading: Boolean = true,
    val loadError: ErrorCode? = null,
    val folders: List<LibraryFolder> = emptyList(),
    val documents: List<LibraryDocument> = emptyList(),
    val filter: LibraryFilter = LibraryFilter.All,
    val uploadProgress: Map<String, UploadProgress> = emptyMap(),
    val failedUploads: Map<String, String?> = emptyMap(),
    val offline: Map<String, OfflineDocumentEntity> = emptyMap(),
    val isWorking: Boolean = false,
    val error: ErrorCode? = null,
    val message: LibraryMessage? = null,
    val folderDraft: FolderDraft? = null,
    val versionsFor: String? = null,
    val versions: List<DocumentVersion> = emptyList(),
    val movingDocumentId: String? = null,
    val confirmDeleteId: String? = null,
) {
    val visibleDocuments: List<LibraryDocument> get() = documents.visibleIn(filter)
    val selectedFolder: LibraryFolder?
        get() = (filter as? LibraryFilter.Folder)?.let { selected -> folders.firstOrNull { it.folderId == selected.folderId } }
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class LibraryViewModel(
    private val session: StudySession,
    private val library: LibraryRepository,
    private val importer: FileImporter,
    private val offline: OfflineStore,
    private val indexer: PrivateLibraryIndex? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(LibraryUiState())
    val state = mutableState.asStateFlow()
    val isIndexAvailable: Boolean get() = indexer != null
    private var observation: Job? = null
    private val versionsTarget = MutableStateFlow<String?>(null)

    init {
        observe()
        viewModelScope.launch {
            versionsTarget.flatMapLatest { documentId ->
                if (documentId == null) flowOf(emptyList()) else library.observeVersions(session, documentId)
            }.catch { emit(emptyList()) }.collect { versions -> mutableState.update { it.copy(versions = versions) } }
        }
    }

    fun retry() = observe()

    fun onFilterSelected(filter: LibraryFilter) = mutableState.update { it.copy(filter = filter) }

    fun onDismissMessage() = mutableState.update { it.copy(message = null, error = null) }

    fun onUpload(uri: Uri, replacing: LibraryDocument? = null) = work(LibraryMessage.UPLOAD_QUEUED) {
        val imported = importer.import(uri)
        val folder = replacing?.folderId ?: (state.value.filter as? LibraryFilter.Folder)?.folderId
        try {
            library.enqueueUpload(session, imported, folder, replacing)
        } catch (failure: Exception) {
            imported.file.delete()
            throw failure
        }
    }

    fun onRetryUpload(document: LibraryDocument) = work { library.retryUpload(session, document.documentId) }

    fun onPrepareIndex(document: LibraryDocument) = work {
        indexer?.prepare(document.metadata)
    }

    fun onStartCreateFolder() = mutableState.update { it.copy(folderDraft = FolderDraft(null, "")) }

    fun onStartRenameFolder(folder: LibraryFolder) =
        mutableState.update { it.copy(folderDraft = FolderDraft(folder.folderId, folder.name)) }

    fun onFolderNameChanged(name: String) =
        mutableState.update { it.copy(folderDraft = it.folderDraft?.copy(name = name, error = null)) }

    fun onDismissFolderDraft() = mutableState.update { it.copy(folderDraft = null) }

    fun onSaveFolder() {
        val draft = state.value.folderDraft ?: return
        val error = LibraryValidation.folderName(draft.name, state.value.folders, draft.folderId)
        if (error != null) {
            mutableState.update { it.copy(folderDraft = draft.copy(error = error)) }
            return
        }
        mutableState.update { it.copy(folderDraft = null) }
        work(LibraryMessage.FOLDER_SAVED) {
            if (draft.folderId == null) {
                val folder = library.createFolder(session, draft.name)
                mutableState.update { it.copy(filter = LibraryFilter.Folder(folder.folderId)) }
            } else {
                library.renameFolder(session, draft.folderId, draft.name)
            }
        }
    }

    fun onDeleteFolder(folder: LibraryFolder) = work {
        library.deleteFolder(session, folder.folderId)
        mutableState.update { it.copy(filter = LibraryFilter.All) }
    }

    fun onStartMove(document: LibraryDocument) = mutableState.update { it.copy(movingDocumentId = document.documentId) }

    fun onDismissMove() = mutableState.update { it.copy(movingDocumentId = null) }

    fun onMoveTo(folderId: String?) {
        val documentId = state.value.movingDocumentId ?: return
        mutableState.update { it.copy(movingDocumentId = null) }
        work { library.moveDocument(session, documentId, folderId) }
    }

    fun onMoveToTrash(document: LibraryDocument) = work(LibraryMessage.MOVED_TO_TRASH) {
        library.moveToTrash(session, document.documentId)
    }

    fun onRestore(document: LibraryDocument) = work(LibraryMessage.RESTORED) {
        library.restore(session, document.documentId)
    }

    fun onRequestDeletePermanently(document: LibraryDocument) =
        mutableState.update { it.copy(confirmDeleteId = document.documentId) }

    fun onDismissDelete() = mutableState.update { it.copy(confirmDeleteId = null) }

    fun onConfirmDeletePermanently() {
        val documentId = state.value.confirmDeleteId ?: return
        mutableState.update { it.copy(confirmDeleteId = null) }
        work(LibraryMessage.DELETED) {
            offline.removeDocument(session, documentId)
            library.deletePermanently(session, documentId)
        }
    }

    fun onToggleVersions(document: LibraryDocument) {
        val next = if (state.value.versionsFor == document.documentId) null else document.documentId
        mutableState.update { it.copy(versionsFor = next, versions = emptyList()) }
        versionsTarget.value = next
    }

    fun onDownloadOffline(document: LibraryDocument) = work(LibraryMessage.DOWNLOAD_STARTED) {
        offline.download(session, document.metadata)
    }

    fun onRemoveOffline(document: LibraryDocument) = work {
        offline.removeDocument(session, document.documentId)
    }

    private fun observe() {
        observation?.cancel()
        mutableState.update { it.copy(isLoading = true, loadError = null) }
        observation = viewModelScope.launch {
            combine(
                library.observeFolders(session),
                library.observeDocuments(session),
                library.observeUploadProgress(session).onStart { emit(emptyMap()) }.catch { emit(emptyMap()) },
                library.observeFailedUploads(session).onStart { emit(emptyMap()) }.catch { emit(emptyMap()) },
                offline.observeAll(session.userId).onStart { emit(emptyList()) }.catch { emit(emptyList()) },
            ) { folders, documents, progress, failed, offlineEntries ->
                LibrarySnapshot(
                    folders, documents, progress, failed,
                    offlineEntries.filter { it.workspaceId == session.workspaceId }.associateBy { it.documentId },
                )
            }.catch { failure ->
                if (failure is CancellationException) throw failure
                mutableState.update { it.copy(isLoading = false, loadError = failure.toErrorCode()) }
            }.collect { snapshot ->
                mutableState.update { current ->
                    val filter = current.filter
                    val keepFilter = filter !is LibraryFilter.Folder || snapshot.folders.any { it.folderId == filter.folderId }
                    current.copy(
                        isLoading = false,
                        loadError = null,
                        folders = snapshot.folders,
                        documents = snapshot.documents,
                        uploadProgress = snapshot.progress,
                        failedUploads = snapshot.failed,
                        offline = snapshot.offline,
                        filter = if (keepFilter) filter else LibraryFilter.All,
                    )
                }
            }
        }
    }

    private fun work(success: LibraryMessage? = null, block: suspend () -> Unit) {
        if (state.value.isWorking) return
        mutableState.update { it.copy(isWorking = true, error = null, message = null) }
        viewModelScope.launch {
            try {
                block()
                mutableState.update { it.copy(isWorking = false, message = success) }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (failure: Exception) {
                mutableState.update { it.copy(isWorking = false, error = failure.toErrorCode()) }
            }
        }
    }

    private data class LibrarySnapshot(
        val folders: List<LibraryFolder>,
        val documents: List<LibraryDocument>,
        val progress: Map<String, UploadProgress>,
        val failed: Map<String, String?>,
        val offline: Map<String, OfflineDocumentEntity>,
    )
}
