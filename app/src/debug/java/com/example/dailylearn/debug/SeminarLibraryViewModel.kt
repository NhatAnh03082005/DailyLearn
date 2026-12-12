package com.example.dailylearn.debug

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.DocumentMetadata
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class SeminarLibraryState(
    val documents: List<DocumentMetadata> = emptyList(),
    val refreshing: Boolean = false,
    val uploading: Boolean = false,
    val error: ErrorCode? = null,
)

internal class SeminarLibraryViewModel(
    private val workspaceId: String,
    private val repository: SeminarSearchRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SeminarLibraryState())
    val state = mutableState.asStateFlow()

    fun refresh() {
        val current = mutableState.value
        if (current.refreshing || current.uploading) return
        mutableState.value = current.copy(refreshing = true, error = null)
        viewModelScope.launch {
            try {
                mutableState.value = SeminarLibraryState(documents = repository.uploads(workspaceId))
            } catch (failure: StudyDataException) {
                mutableState.value = current.copy(error = failure.code)
            }
        }
    }

    fun upload(context: Context, uri: Uri, replacing: DocumentMetadata? = null) {
        val current = mutableState.value
        if (current.refreshing || current.uploading) return
        mutableState.value = current.copy(uploading = true, error = null)
        viewModelScope.launch {
            try {
                val document = repository.upload(context.applicationContext, workspaceId, uri, replacing)
                val documents = current.documents.filterNot { it.documentId == document.documentId } + document
                mutableState.value = SeminarLibraryState(documents = documents)
            } catch (failure: StudyDataException) {
                mutableState.value = current.copy(error = failure.code)
            }
        }
    }

    fun reportVersionConflict() {
        mutableState.value = mutableState.value.copy(error = ErrorCode.CONFLICT)
    }

    fun setIndexed(document: DocumentMetadata, indexed: Boolean) {
        val current = mutableState.value
        if (current.refreshing || current.uploading) return
        mutableState.value = current.copy(uploading = true, error = null)
        viewModelScope.launch {
            try {
                val updated = repository.setIndexed(document, indexed)
                mutableState.value = SeminarLibraryState(
                    documents = current.documents.map { if (it.documentId == updated.documentId) updated else it }
                )
            } catch (failure: StudyDataException) {
                val latest = try {
                    repository.uploads(workspaceId)
                } catch (_: StudyDataException) {
                    current.documents
                }
                mutableState.value = current.copy(documents = latest, error = failure.code)
            }
        }
    }
}
