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

internal data class KnowledgeTreeState(
    val topics: List<KnowledgeTopic> = emptyList(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    val loadFailed: Boolean = false,
    val saveFailed: Boolean = false,
    val deleteBlocked: Boolean = false,
    val editing: Boolean = false,
    val draft: KnowledgeTopic? = null,
    val pageText: String = "",
)

internal class KnowledgeTreeViewModel(private val dao: KnowledgeTreeDao, private val session: StudySession) : ViewModel() {
    private val mutableState = MutableStateFlow(KnowledgeTreeState())
    val state = mutableState.asStateFlow()
    private var observation: Job? = null

    init { load() }

    fun load() {
        if (observation?.isActive == true) return
        mutableState.update { it.copy(loading = true, loadFailed = false) }
        observation = viewModelScope.launch {
            try {
                dao.observe(session.userId, session.workspaceId).collect { topics ->
                    mutableState.update { it.copy(topics = topics, loading = false) }
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (_: Exception) {
                mutableState.update { it.copy(loading = false, loadFailed = true) }
            }
        }
    }

    fun create(parentId: String? = null) {
        if (state.value.saving) return
        mutableState.update {
            it.copy(editing = true, draft = KnowledgeTopic(UUID.randomUUID().toString(), session.userId,
                session.workspaceId, "", parentId, 0), pageText = "", saveFailed = false, deleteBlocked = false)
        }
    }

    fun edit(topic: KnowledgeTopic) {
        if (state.value.saving) return
        mutableState.update {
            it.copy(editing = true, draft = topic, pageText = topic.pageNumber?.toString() ?: "",
                saveFailed = false, deleteBlocked = false)
        }
    }

    fun title(value: String) { mutableState.update { it.copy(draft = it.draft?.copy(title = value)) } }
    fun parent(value: String?) { mutableState.update { it.copy(draft = it.draft?.copy(parentId = value)) } }
    fun material(id: String?, version: Int?) {
        mutableState.update { it.copy(draft = it.draft?.copy(documentId = id, documentVersion = version), pageText = "") }
    }
    fun material(citation: Citation) {
        mutableState.update {
            it.copy(
                draft = it.draft?.copy(documentId = citation.documentId, documentVersion = citation.documentVersion),
                pageText = citation.pageNumber.toString(),
            )
        }
    }
    fun page(value: String) {
        if (value.length <= 6 && value.all(Char::isDigit)) mutableState.update { it.copy(pageText = value) }
    }
    fun dismiss() {
        if (!state.value.saving) mutableState.update { it.copy(editing = false, draft = null, saveFailed = false) }
    }

    fun save() {
        val state = state.value
        val draft = state.draft ?: return
        val page = state.pageText.toIntOrNull()
        if (draft.title.isBlank() || (draft.documentId != null && (page == null || page < 1))) return
        val updated = draft.copy(pageNumber = if (draft.documentId == null) null else page)
        val isNew = state.topics.none { it.id == updated.id }
        write {
            dao.save(updated, isNew)
            mutableState.update { it.copy(editing = false, draft = null) }
        }
    }

    fun toggle(topic: KnowledgeTopic) = write {
        check(dao.setCompleted(topic.id, session.userId, session.workspaceId, !topic.completed) == 1)
    }

    fun move(topic: KnowledgeTopic, direction: Int) = write {
        dao.move(topic.id, session.userId, session.workspaceId, direction)
    }

    fun moveOnMap(topic: KnowledgeTopic, x: Float, y: Float) = write {
        dao.moveOnMap(topic.id, session.userId, session.workspaceId, x, y)
    }

    fun delete(topic: KnowledgeTopic) = write {
        if (!dao.deleteLeaf(topic.id, session.userId, session.workspaceId)) {
            mutableState.update { it.copy(deleteBlocked = true) }
        }
    }

    private fun write(action: suspend () -> Unit) {
        if (state.value.saving) return
        mutableState.update { it.copy(saving = true, saveFailed = false, deleteBlocked = false) }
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
