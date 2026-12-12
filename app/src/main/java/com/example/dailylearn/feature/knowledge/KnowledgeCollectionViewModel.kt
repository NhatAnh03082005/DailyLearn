package com.example.dailylearn.feature.knowledge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.StudySession
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class CollectionState(
    val notes: List<KnowledgeNote> = emptyList(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    val loadFailed: Boolean = false,
    val saveFailed: Boolean = false,
    val draftCitation: Citation? = null,
    val editingNote: KnowledgeNote? = null,
    val draftText: String = "",
)

internal class KnowledgeCollectionViewModel(
    private val dao: KnowledgeCollectionDao,
    private val session: StudySession,
) : ViewModel() {
    private val mutableState = MutableStateFlow(CollectionState())
    val state = mutableState.asStateFlow()
    private var observation: Job? = null

    init { load() }

    fun load() {
        if (observation?.isActive == true) return
        mutableState.update { it.copy(loading = true, loadFailed = false) }
        observation = viewModelScope.launch {
            try {
                dao.observe(session.userId, session.workspaceId).collect { notes ->
                    mutableState.update { it.copy(notes = notes, loading = false) }
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                mutableState.update { it.copy(loading = false, loadFailed = true) }
            }
        }
    }

    fun startSave(citation: Citation) {
        startSaveWithText(citation, "")
    }

    fun startSaveWithText(citation: Citation, text: String) {
        if (state.value.saving) return
        if (citation.documentId.isBlank() || citation.documentVersion < 1 || citation.pageNumber < 1) {
            mutableState.update { it.copy(saveFailed = true) }
            return
        }
        mutableState.update { it.copy(draftCitation = citation, editingNote = null, draftText = text, saveFailed = false) }
    }

    fun startEdit(note: KnowledgeNote) {
        if (state.value.saving) return
        mutableState.update { it.copy(draftCitation = note.citation(), editingNote = note, draftText = note.note, saveFailed = false) }
    }

    fun setDraft(text: String) { mutableState.update { it.copy(draftText = text) } }

    fun dismiss() {
        if (!state.value.saving) {
            mutableState.update { it.copy(draftCitation = null, editingNote = null, draftText = "", saveFailed = false) }
        }
    }

    fun save() {
        val draft = state.value
        val citation = draft.draftCitation ?: return
        if (draft.editingNote == null && draft.draftText.isBlank() && citation.excerpt.isBlank()) return
        write {
            if (draft.editingNote == null) {
                dao.insert(KnowledgeNote(
                    id = UUID.randomUUID().toString(),
                    userId = session.userId,
                    workspaceId = session.workspaceId,
                    documentId = citation.documentId,
                    documentVersion = citation.documentVersion,
                    pageNumber = citation.pageNumber,
                    chunkId = citation.chunkId,
                    excerpt = citation.excerpt,
                    note = draft.draftText.trim(),
                    createdAtMillis = System.currentTimeMillis(),
                ))
            } else {
                check(dao.updateNote(draft.editingNote.id, session.userId, session.workspaceId, draft.draftText.trim()) == 1)
            }
            mutableState.update { it.copy(draftCitation = null, editingNote = null, draftText = "") }
        }
    }

    fun delete(note: KnowledgeNote) = write {
        check(dao.delete(note.id, session.userId, session.workspaceId) == 1)
    }

    private fun write(action: suspend () -> Unit) {
        if (state.value.saving) return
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
