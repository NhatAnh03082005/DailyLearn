package com.example.dailylearn.feature.knowledge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.KnowledgeRepository
import com.example.dailylearn.core.data.SearchRequest
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.Citation
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Results(val citations: List<Citation>) : SearchState
    data class Failed(val error: ErrorCode) : SearchState
}

internal class KnowledgeViewModel(private val repository: KnowledgeRepository) : ViewModel() {
    private val mutableState = MutableStateFlow<SearchState>(SearchState.Idle)
    val state = mutableState.asStateFlow()
    private var searchJob: Job? = null

    fun search(request: SearchRequest) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            mutableState.value = SearchState.Loading
            mutableState.value = try {
                SearchState.Results(repository.search(request))
            } catch (failure: StudyDataException) {
                SearchState.Failed(failure.code)
            }
        }
    }
}
