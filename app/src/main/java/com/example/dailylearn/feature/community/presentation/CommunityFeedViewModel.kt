package com.example.dailylearn.feature.community.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.domain.CommunityPost
import com.example.dailylearn.feature.community.domain.CommunityPostRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface CommunityFeedState {
    data object Loading : CommunityFeedState
    data class Ready(val posts: List<CommunityPost>) : CommunityFeedState
    data class Failed(val code: ErrorCode) : CommunityFeedState
}

internal class CommunityFeedViewModel(
    private val session: StudySession,
    private val repository: CommunityPostRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow<CommunityFeedState>(CommunityFeedState.Loading)
    val state = mutableState.asStateFlow()
    private var load: Job? = null

    fun refresh() {
        load?.cancel()
        mutableState.value = CommunityFeedState.Loading
        load = viewModelScope.launch {
            mutableState.value = try {
                CommunityFeedState.Ready(repository.listPosts(session))
            } catch (error: StudyDataException) {
                CommunityFeedState.Failed(error.code)
            }
        }
    }
}
