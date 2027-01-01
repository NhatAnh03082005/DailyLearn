package com.example.dailylearn.feature.community.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.domain.CommunityBoard
import com.example.dailylearn.feature.community.domain.CommunityFeedItem
import com.example.dailylearn.feature.community.domain.CommunityPage
import com.example.dailylearn.feature.community.domain.CommunityPostRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface CommunityFeedState {
    data object Loading : CommunityFeedState
    data class Ready(
        val items: List<CommunityFeedItem>,
        val next: String? = null,
        val loadingMore: Boolean = false,
        val pageError: ErrorCode? = null,
    ) : CommunityFeedState
    data class Failed(val code: ErrorCode) : CommunityFeedState
}

internal class CommunityFeedViewModel(
    private val session: StudySession,
    private val repository: CommunityPostRepository,
    private val pageLoader: (suspend (String?) -> CommunityPage<CommunityFeedItem>)? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow<CommunityFeedState>(CommunityFeedState.Loading)
    val state = mutableState.asStateFlow()
    private var load: Job? = null

    fun more() {
        val current = mutableState.value as? CommunityFeedState.Ready ?: return
        val cursor = current.next ?: return
        val board = repository as? CommunityBoard ?: return
        if (current.loadingMore) return
        mutableState.value = current.copy(loadingMore = true, pageError = null)
        load = viewModelScope.launch {
            mutableState.value = try {
                val page = pageLoader?.invoke(cursor) ?: board.posts(session, cursor)
                CommunityFeedState.Ready((current.items + page.items).distinctBy { it.id }, page.next)
            } catch (failure: StudyDataException) {
                current.copy(pageError = failure.code)
            }
        }
    }

    fun refresh() {
        load?.cancel()
        mutableState.value = CommunityFeedState.Loading
        load = viewModelScope.launch {
            mutableState.value = try {
                val page = pageLoader?.invoke(null) ?: (repository as? CommunityBoard)?.posts(session)
                if (page == null) CommunityFeedState.Ready(repository.listPosts(session))
                else CommunityFeedState.Ready(page.items, page.next)
            } catch (error: StudyDataException) {
                CommunityFeedState.Failed(error.code)
            }
        }
    }
}
