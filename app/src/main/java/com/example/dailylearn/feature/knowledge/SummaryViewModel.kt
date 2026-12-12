package com.example.dailylearn.feature.knowledge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.StudySession
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class SummaryState(
    val versions: List<SummaryVersion> = emptyList(),
    val loadingVersions: Boolean = true,
    val loadFailed: Boolean = false,
    val selectedDocumentId: String? = null,
    val length: String = "short",
    val generating: Boolean = false,
    val saving: Boolean = false,
    val generationError: ErrorCode? = null,
    val saveFailed: Boolean = false,
    val generated: GeneratedSummary? = null,
    val summaryId: String? = null,
)

internal class SummaryViewModel(
    private val gateway: SummaryGateway,
    private val dao: SummaryDao,
    private val session: StudySession,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SummaryState())
    val state = mutableState.asStateFlow()
    private var observeJob: Job? = null
    private var generateJob: Job? = null

    init { load() }

    fun load() {
        if (observeJob?.isActive == true) return
        mutableState.update { it.copy(loadingVersions = true, loadFailed = false) }
        observeJob = viewModelScope.launch {
            try {
                dao.observe(session.userId, session.workspaceId).collect { versions ->
                    mutableState.update { it.copy(versions = versions, loadingVersions = false) }
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                mutableState.update { it.copy(loadingVersions = false, loadFailed = true) }
            }
        }
    }

    fun selectDocument(id: String) {
        if (!state.value.generating && !state.value.saving) {
            mutableState.update { it.copy(selectedDocumentId = id) }
        }
    }

    fun setLength(value: String) {
        if (!state.value.generating && !state.value.saving && value in listOf("short", "medium")) {
            mutableState.update { it.copy(length = value) }
        }
    }

    fun generate(document: DocumentMetadata, language: String) {
        if (state.value.generating || state.value.saving) return
        mutableState.update { it.copy(generating = true, generationError = null, saveFailed = false) }
        generateJob = viewModelScope.launch {
            try {
                val result = gateway.generate(document.documentId, document.documentVersion,
                    session.workspaceId, state.value.length, language)
                mutableState.update { it.copy(generated = result, summaryId = UUID.randomUUID().toString()) }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (failure: StudyDataException) {
                mutableState.update { it.copy(generationError = failure.code) }
            } finally {
                mutableState.update { it.copy(generating = false) }
            }
        }
    }

    fun cancelGeneration() { generateJob?.cancel() }

    fun editSegment(index: Int, text: String) {
        if (state.value.saving || state.value.generating) return
        mutableState.update { current ->
            val result = current.generated ?: return@update current
            if (index !in result.segments.indices) return@update current
            val segments = result.segments.toMutableList()
            segments[index] = segments[index].copy(text = text)
            current.copy(generated = result.copy(segments = segments))
        }
    }

    fun open(version: SummaryVersion) {
        if (state.value.generating || state.value.saving) return
        try {
            mutableState.update {
                it.copy(generated = GeneratedSummary(version.documentId, version.documentVersion, version.segments()),
                    summaryId = version.summaryId, selectedDocumentId = version.documentId, saveFailed = false)
            }
        } catch (_: Exception) {
            mutableState.update { it.copy(saveFailed = true) }
        }
    }

    fun save() {
        val current = state.value
        val summary = current.generated ?: return
        val group = current.summaryId ?: return
        if (current.saving || current.generating || current.loadingVersions || current.loadFailed ||
            summary.segments.isEmpty() || summary.segments.any { it.text.isBlank() }
        ) return
        val expected = current.versions.filter { it.summaryId == group }.maxOfOrNull { it.revision } ?: 0
        val version = SummaryVersion(
            UUID.randomUUID().toString(), group, expected + 1, session.userId, session.workspaceId,
            summary.documentId, summary.documentVersion, encodeSummarySegments(summary.segments), System.currentTimeMillis(),
        )
        mutableState.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            try {
                dao.save(version, expected)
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
