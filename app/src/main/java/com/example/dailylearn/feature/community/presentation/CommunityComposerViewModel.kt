package com.example.dailylearn.feature.community.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.domain.CommunityDraftValidation
import com.example.dailylearn.feature.community.domain.CommunityPostContent
import com.example.dailylearn.feature.community.domain.CommunityPostRepository
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface CommunityComposerUiState {
    data object Loading : CommunityComposerUiState
    data object Missing : CommunityComposerUiState
    data class LoadError(val code: ErrorCode) : CommunityComposerUiState
    data class Editing(
        val original: CommunityPostContent,
        val isNewPost: Boolean,
        val content: CommunityPostContent = original,
        val isPublishing: Boolean = false,
        val savingPrivately: Boolean = false,
        val error: ErrorCode? = null,
    ) : CommunityComposerUiState
    data object Published : CommunityComposerUiState
}

internal class CommunityComposerViewModel(
    private val session: StudySession,
    private val inbox: CommunityDraftInbox,
    private val posts: CommunityPostRepository? = null,
    private val draftId: String? = null,
) : ViewModel() {
    private val requestId = draftId ?: UUID.randomUUID().toString()
    val canPublish: Boolean get() = posts != null
    val hasPrivateDraft: Boolean get() = draftId != null
    private var privateDraft: CommunityDraft? = null
    private val mutableState = MutableStateFlow<CommunityComposerUiState>(CommunityComposerUiState.Loading)
    val state = mutableState.asStateFlow()

    init {
        loadDraft()
    }

    fun loadDraft() {
        if (draftId == null) {
            mutableState.value = CommunityComposerUiState.Editing(
                CommunityPostContent(CommunityDraft.PostType.QUESTION, body = ""),
                isNewPost = true,
            )
            return
        }
        mutableState.value = CommunityComposerUiState.Loading
        viewModelScope.launch {
            mutableState.value = try {
                inbox.get(session, draftId)?.let {
                    privateDraft = it
                    CommunityComposerUiState.Editing(
                        CommunityPostContent(it.postType, it.body, it.title, it.subject),
                        isNewPost = false,
                    )
                } ?: CommunityComposerUiState.Missing
            } catch (failure: StudyDataException) {
                CommunityComposerUiState.LoadError(failure.code)
            }
        }
    }

    private fun edit(change: (CommunityPostContent) -> CommunityPostContent) {
        val editing = state.value as? CommunityComposerUiState.Editing ?: return
        if (editing.isPublishing) return
        mutableState.value = editing.copy(content = change(editing.content), error = null)
    }

    fun changeTitle(title: String) = edit { it.copy(title = title.ifEmpty { null }) }

    fun changeSubject(subject: String) = edit { it.copy(subject = subject.ifEmpty { null }) }

    fun changeBody(body: String) = edit { it.copy(body = body) }

    fun changeType(type: CommunityDraft.PostType) {
        if (draftId == null) edit { it.copy(type = type) }
    }

    fun publishConfirmed() {
        val repository = posts ?: return
        submitEdit { content ->
            repository.publish(session, requestId, content)
            CommunityComposerUiState.Published
        }
    }

    fun savePrivateDraft() {
        val draft = privateDraft ?: return
        submitEdit(savingPrivately = true) { content ->
            val updated = draft.copy(body = content.body, title = content.title, subject = content.subject)
            inbox.submit(session, updated)
            privateDraft = updated
            CommunityComposerUiState.Editing(content, isNewPost = false)
        }
    }

    private fun submitEdit(
        savingPrivately: Boolean = false,
        save: suspend (CommunityPostContent) -> CommunityComposerUiState,
    ) {
        val editing = state.value as? CommunityComposerUiState.Editing ?: return
        if (editing.isPublishing) return
        val content = editing.content.normalized()
        if (!CommunityDraftValidation.isShareableText(content.body, content.title, content.subject)) {
            mutableState.value = editing.copy(error = ErrorCode.INVALID_INPUT)
            return
        }
        // F-CD01: The composer never publishes while loading or editing a draft.
        mutableState.value = editing.copy(isPublishing = true, savingPrivately = savingPrivately, error = null)
        viewModelScope.launch {
            try {
                mutableState.value = save(content)
            } catch (failure: StudyDataException) {
                mutableState.value = editing.copy(error = failure.code)
            }
        }
    }
}
