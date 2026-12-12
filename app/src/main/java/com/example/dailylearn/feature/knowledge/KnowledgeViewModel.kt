package com.example.dailylearn.feature.knowledge

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.KnowledgeRepository
import com.example.dailylearn.core.data.SearchRequest
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Results(val citations: List<Citation>) : SearchState
    data class Failed(val error: ErrorCode) : SearchState
}

internal class KnowledgeViewModel(
    private val repository: KnowledgeRepository,
    private val historyDao: SearchHistoryDao,
    private val session: StudySession,
) : ViewModel() {
    private val mutableState = MutableStateFlow<SearchState>(SearchState.Idle)
    val state = mutableState.asStateFlow()
    private val mutableHistoryError = MutableStateFlow(false)
    val historyError = mutableHistoryError.asStateFlow()
    val history = historyDao.observe(session.userId, session.workspaceId)
        .catch {
            mutableHistoryError.value = true
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private var searchJob: Job? = null

    fun search(request: SearchRequest) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            mutableState.value = SearchState.Loading
            mutableState.value = try {
                val citations = repository.search(request)
                val query = request.query.trim()
                if (query.isNotEmpty()) {
                    try {
                        historyDao.save(SearchHistoryEntry(session.userId, session.workspaceId, query, System.currentTimeMillis()))
                    } catch (failure: kotlinx.coroutines.CancellationException) {
                        throw failure
                    } catch (_: Exception) {
                        mutableHistoryError.value = true
                    }
                }
                SearchState.Results(citations)
            } catch (failure: StudyDataException) {
                SearchState.Failed(failure.code)
            }
        }
    }
}
