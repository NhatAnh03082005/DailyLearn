package com.example.dailylearn.feature.community.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.domain.CommunityDraftValidation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface CommunityComposerUiState {
    data object Loading : CommunityComposerUiState
    data object Missing : CommunityComposerUiState
    data class LoadError(val code: ErrorCode) : CommunityComposerUiState
    data class Editing(
        val original: CommunityDraft,
        val draft: CommunityDraft = original,
        val isPublishing: Boolean = false,
        val error: ErrorCode? = null,
    ) : CommunityComposerUiState
    data object Published : CommunityComposerUiState
}

internal class CommunityComposerViewModel(
    private val session: StudySession,
    private val draftId: String,
    private val inbox: CommunityDraftInbox,
    private val publish: (suspend (StudySession, CommunityDraft) -> Unit)? = null,
) : ViewModel() {
    val canPublish: Boolean get() = publish != null
    private val mutableState = MutableStateFlow<CommunityComposerUiState>(CommunityComposerUiState.Loading)
    val state = mutableState.asStateFlow()

    init {
        loadDraft()
    }

    fun loadDraft() {
        mutableState.value = CommunityComposerUiState.Loading
        viewModelScope.launch {
            mutableState.value = try {
                inbox.get(session, draftId)?.let { CommunityComposerUiState.Editing(it) }
                    ?: CommunityComposerUiState.Missing
            } catch (failure: StudyDataException) {
                CommunityComposerUiState.LoadError(failure.code)
            }
        }
    }

    private fun edit(change: (CommunityDraft) -> CommunityDraft) {
        val editing = state.value as? CommunityComposerUiState.Editing ?: return
        if (editing.isPublishing) return
        mutableState.value = editing.copy(draft = change(editing.draft), error = null)
    }

    fun changeTitle(title: String) = edit { it.copy(title = title.ifEmpty { null }) }

    fun changeSubject(subject: String) = edit { it.copy(subject = subject.ifEmpty { null }) }

    fun changeBody(body: String) = edit { it.copy(body = body) }

    fun publishConfirmed() {
        val post = publish ?: return
        submitEdit { draft ->
            post(session, draft)
            CommunityComposerUiState.Published
        }
    }

    fun savePrivateDraft() {
        if (canPublish) return
        submitEdit { draft ->
            inbox.submit(session, draft)
            CommunityComposerUiState.Editing(draft)
        }
    }

    private fun submitEdit(save: suspend (CommunityDraft) -> CommunityComposerUiState) {
        val editing = state.value as? CommunityComposerUiState.Editing ?: return
        if (editing.isPublishing) return
        val draft = editing.draft.let {
            it.copy(
                body = it.body.trim(),
                title = it.title?.trim()?.ifBlank { null },
                subject = it.subject?.trim()?.ifBlank { null },
            )
        }
        if (!CommunityDraftValidation.isShareable(draft)) {
            mutableState.value = editing.copy(error = ErrorCode.INVALID_INPUT)
            return
        }
        // F-CD01: The composer never publishes while loading or editing a draft.
        mutableState.value = editing.copy(isPublishing = true, error = null)
        viewModelScope.launch {
            try {
                mutableState.value = save(draft)
            } catch (failure: StudyDataException) {
                mutableState.value = editing.copy(error = failure.code)
            }
        }
    }
}
