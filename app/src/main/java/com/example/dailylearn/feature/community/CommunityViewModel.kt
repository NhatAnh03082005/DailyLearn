package com.example.dailylearn.feature.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal data class CommunityComposerState(
    val editingPostId: String? = null,
    val subject: String = CommunitySubjects.DERIVATIVES,
    val title: String = "",
    val body: String = "",
    val validationError: Boolean = false,
    val submitting: Boolean = false,
)

internal data class CommunityUiState(
    val actor: CommunityActor,
    val selectedSubject: String? = null,
    val posts: List<CommunityPost> = emptyList(),
    val selectedPost: CommunityPost? = null,
    val comments: List<CommunityComment> = emptyList(),
    val composer: CommunityComposerState = CommunityComposerState(),
    val commentDraft: String = "",
    val commentError: Boolean = false,
    val commentSubmitting: Boolean = false,
    val deleting: Boolean = false,
    val error: ErrorCode? = null,
    val reportSubmitted: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class CommunityViewModel(
    private val actor: CommunityActor,
    private val repository: CommunityRepository,
) : ViewModel() {

    private val subjectFilterState = MutableStateFlow<String?>(null)
    private val selectedPostIdState = MutableStateFlow<String?>(null)
    private val composerState = MutableStateFlow(CommunityComposerState())
    private val commentDraftState = MutableStateFlow("")
    private val commentErrorState = MutableStateFlow(false)
    private val commentSubmittingState = MutableStateFlow(false)
    private val deletingState = MutableStateFlow(false)
    private val errorState = MutableStateFlow<ErrorCode?>(null)
    private val reportSubmittedState = MutableStateFlow(false)

    private val postsFlow = subjectFilterState.flatMapLatest { filter ->
        repository.observePosts(filter, actor.userId)
    }
    private val postDetailFlow = selectedPostIdState.flatMapLatest { id ->
        if (id == null) flowOf(null) else repository.observePost(id, actor.userId)
    }
    private val commentsFlow = selectedPostIdState.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeComments(id)
    }

    init {
        if (repository is LocalCommunityRepository) {
            viewModelScope.launch {
                runCatching { repository.seedStarterPostsIfEmpty() }
            }
        }
    }

    val state: StateFlow<CommunityUiState> = combine(
        combine(subjectFilterState, postsFlow, postDetailFlow, commentsFlow) { filter, posts, detail, comments ->
            FeedSlice(filter, posts, detail, comments)
        },
        combine(composerState, commentDraftState, commentErrorState, errorState, reportSubmittedState) { comp, draft, cErr, err, reported ->
            FormSlice(comp, draft, cErr, err, reported)
        },
        combine(commentSubmittingState, deletingState) { cSub, del -> cSub to del },
    ) { feed, form, (commentSubmitting, deleting) ->
        CommunityUiState(
            actor = actor,
            selectedSubject = feed.filter,
            posts = feed.posts,
            selectedPost = feed.detail,
            comments = feed.comments,
            composer = form.composer,
            commentDraft = form.commentDraft,
            commentError = form.commentError,
            commentSubmitting = commentSubmitting,
            deleting = deleting,
            error = form.error,
            reportSubmitted = form.reportSubmitted,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CommunityUiState(actor = actor),
    )

    fun selectSubject(subject: String?) {
        subjectFilterState.value = subject
    }

    fun openPost(postId: String) {
        selectedPostIdState.value = postId
        reportSubmittedState.value = false
        commentErrorState.value = false
        errorState.value = null
    }

    fun prefillComposer(subject: String?, title: String?, body: String?) {
        composerState.value = CommunityComposerState(
            subject = CommunitySubjects.inferFromTopic(subject),
            title = title.orEmpty().take(CommunityValidation.TITLE_MAX),
            body = body.orEmpty().take(CommunityValidation.BODY_MAX),
        )
        errorState.value = null
    }

    fun startEditPost(post: CommunityPost) {
        composerState.value = CommunityComposerState(
            editingPostId = post.id,
            subject = post.subject,
            title = post.title,
            body = post.body,
        )
    }

    fun updateComposerSubject(subject: String) {
        composerState.value = composerState.value.copy(subject = subject)
    }

    fun updateComposerTitle(title: String) {
        composerState.value = composerState.value.copy(title = title, validationError = false)
    }

    fun updateComposerBody(body: String) {
        composerState.value = composerState.value.copy(body = body, validationError = false)
    }

    fun publishComposer(onDone: (postId: String, wasEditing: Boolean) -> Unit) {
        val draft = composerState.value
        if (draft.submitting) return
        if (!CommunityValidation.isValidPost(draft.title, draft.body, draft.subject)) {
            composerState.value = draft.copy(validationError = true)
            return
        }
        val wasEditing = draft.editingPostId != null
        composerState.value = draft.copy(submitting = true, validationError = false)
        viewModelScope.launch {
            try {
                val id = if (draft.editingPostId == null) {
                    repository.createPost(actor, draft.subject, draft.title, draft.body)
                } else {
                    repository.updatePost(actor, draft.editingPostId, draft.subject, draft.title, draft.body)
                    draft.editingPostId
                }
                composerState.value = CommunityComposerState()
                errorState.value = null
                onDone(id, wasEditing)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: StudyDataException) {
                errorState.value = failure.code
                composerState.value = composerState.value.copy(submitting = false)
            } catch (_: Exception) {
                errorState.value = ErrorCode.UNAVAILABLE
                composerState.value = composerState.value.copy(submitting = false)
            }
        }
    }

    fun toggleLike(postId: String) {
        viewModelScope.launch {
            try {
                repository.toggleLike(actor, postId)
                errorState.value = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: StudyDataException) {
                errorState.value = failure.code
            } catch (_: Exception) {
                errorState.value = ErrorCode.UNAVAILABLE
            }
        }
    }

    fun toggleResolved(post: CommunityPost) {
        viewModelScope.launch {
            try {
                repository.setResolved(actor, post.id, !post.isResolved)
                errorState.value = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: StudyDataException) {
                errorState.value = failure.code
            } catch (_: Exception) {
                errorState.value = ErrorCode.UNAVAILABLE
            }
        }
    }

    fun deletePost(postId: String, onDeleted: () -> Unit) {
        if (deletingState.value) return
        deletingState.value = true
        viewModelScope.launch {
            try {
                repository.deletePost(actor, postId)
                if (selectedPostIdState.value == postId) selectedPostIdState.value = null
                errorState.value = null
                onDeleted()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: StudyDataException) {
                errorState.value = failure.code
            } catch (_: Exception) {
                errorState.value = ErrorCode.UNAVAILABLE
            } finally {
                deletingState.value = false
            }
        }
    }

    fun updateCommentDraft(text: String) {
        commentDraftState.value = text
        if (commentErrorState.value && text.isNotBlank()) {
            commentErrorState.value = false
        }
    }

    fun postComment(postId: String) {
        if (commentSubmittingState.value) return
        val text = commentDraftState.value
        if (!CommunityValidation.isValidComment(text)) {
            commentErrorState.value = true
            return
        }
        commentSubmittingState.value = true
        viewModelScope.launch {
            try {
                repository.addComment(actor, postId, text)
                commentDraftState.value = ""
                commentErrorState.value = false
                errorState.value = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: StudyDataException) {
                errorState.value = failure.code
            } catch (_: Exception) {
                errorState.value = ErrorCode.UNAVAILABLE
            } finally {
                commentSubmittingState.value = false
            }
        }
    }

    fun reportPost(postId: String, reason: String) {
        viewModelScope.launch {
            try {
                repository.reportPost(actor, postId, reason)
                reportSubmittedState.value = true
                errorState.value = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: StudyDataException) {
                errorState.value = failure.code
            } catch (_: Exception) {
                errorState.value = ErrorCode.UNAVAILABLE
            }
        }
    }

    fun clearReportNotice() {
        reportSubmittedState.value = false
    }

    private data class FeedSlice(
        val filter: String?,
        val posts: List<CommunityPost>,
        val detail: CommunityPost?,
        val comments: List<CommunityComment>,
    )

    private data class FormSlice(
        val composer: CommunityComposerState,
        val commentDraft: String,
        val commentError: Boolean,
        val error: ErrorCode?,
        val reportSubmitted: Boolean,
    )
}
