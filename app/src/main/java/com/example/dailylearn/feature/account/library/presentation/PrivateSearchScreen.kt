package com.example.dailylearn.feature.account.library.presentation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.account.library.domain.LibrarySearchHit
import com.example.dailylearn.feature.account.library.domain.LibrarySearchMode
import com.example.dailylearn.feature.account.library.domain.LibrarySearchResult
import com.example.dailylearn.feature.account.library.domain.PrivateLibrarySearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class PrivateSearchState(
    val query: String = "",
    val mode: LibrarySearchMode = LibrarySearchMode.OFFLINE,
    val result: LibrarySearchResult? = null,
    val error: ErrorCode? = null,
    val loading: Boolean = false,
)

internal class PrivateSearchViewModel(private val repository: PrivateLibrarySearch) : ViewModel() {
    private val mutableState = MutableStateFlow(PrivateSearchState())
    val state = mutableState.asStateFlow()
    private var job: Job? = null

    fun edit(query: String) = mutableState.update { it.copy(query = query, result = null, error = null) }

    fun select(mode: LibrarySearchMode) =
        mutableState.update { it.copy(mode = mode, result = null, error = null) }

    fun search() {
        val current = state.value
        if (current.loading || current.query.isBlank()) return
        mutableState.update { it.copy(loading = true, result = null, error = null) }
        job = viewModelScope.launch {
            try {
                val result = repository.search(current.query.trim(), current.mode)
                mutableState.update { it.copy(result = result) }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (error: StudyDataException) {
                mutableState.update { it.copy(error = error.code) }
            } catch (_: Exception) {
                mutableState.update { it.copy(error = ErrorCode.UNAVAILABLE) }
            } finally {
                mutableState.update { it.copy(loading = false) }
            }
        }
    }

    fun cancel() { job?.cancel() }
}

@Composable
internal fun PrivateSearchScreen(model: PrivateSearchViewModel, onOpen: (LibrarySearchHit) -> Unit, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    FeatureScreen(stringResource(R.string.library_private_search), onBack) {
        Row {
            FilterChip(selected = state.mode == LibrarySearchMode.OFFLINE, enabled = !state.loading,
                onClick = { model.select(LibrarySearchMode.OFFLINE) },
                label = { Text(stringResource(R.string.library_search_saved)) })
            FilterChip(selected = state.mode == LibrarySearchMode.ONLINE, enabled = !state.loading,
                onClick = { model.select(LibrarySearchMode.ONLINE) },
                label = { Text(stringResource(R.string.library_search_semantic)) })
        }
        OutlinedTextField(value = state.query, enabled = !state.loading, onValueChange = model::edit,
            label = { Text(stringResource(R.string.reader_search_hint)) }, modifier = Modifier.fillMaxWidth())
        if (state.loading) {
            CircularProgressIndicator()
            Button(onClick = model::cancel) { Text(stringResource(R.string.assessment_cancel)) }
        } else {
            Button(onClick = model::search, enabled = state.query.isNotBlank()) { Text(stringResource(R.string.reader_search)) }
        }
        state.error?.let { StudyError(it) }
        state.result?.let { result ->
            if (result.missingPages > 0) Text(stringResource(R.string.library_search_missing_pages, result.missingPages))
            if (result.hits.isEmpty()) Text(stringResource(R.string.reader_search_empty))
            result.hits.forEach { hit ->
                ElevatedCard(onClick = { onOpen(hit) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.reader_version_title, hit.title, hit.version))
                    Text(stringResource(R.string.reader_bookmark_page, hit.page))
                    Text(hit.excerpt)
                }
            }
        }
    }
}
