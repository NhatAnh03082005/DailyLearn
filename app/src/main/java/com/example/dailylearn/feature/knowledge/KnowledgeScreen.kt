package com.example.dailylearn.feature.knowledge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.data.SearchRequest
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError

@Composable
internal fun KnowledgeScreen(
    model: KnowledgeViewModel,
    initialRequest: SearchRequest,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
    onOpenPlanner: () -> Unit,
    onOpenSummaryPreview: () -> Unit,
    onOpenTreePreview: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val history by model.history.collectAsStateWithLifecycle()
    val historyError by model.historyError.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf(initialRequest.query) }
    FeatureScreen(stringResource(R.string.feature_knowledge), onBack) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOpenPlanner) {
                Text(stringResource(R.string.planner_title))
            }
            OutlinedButton(onClick = onOpenSummaryPreview) {
                Text(stringResource(R.string.summary_preview_title))
            }
            OutlinedButton(onClick = onOpenTreePreview) {
                Text(stringResource(R.string.tree_preview_title))
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.search_query)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        Button(onClick = { model.search(initialRequest.copy(query = query)) }) {
            Text(stringResource(R.string.search))
        }
        if (historyError) {
            Text(stringResource(R.string.search_history_error), color = MaterialTheme.colorScheme.error)
        }
        when (val result = state) {
            SearchState.Idle -> Unit
            SearchState.Loading -> CircularProgressIndicator()
            is SearchState.Failed -> StudyError(result.error)
            is SearchState.Results -> {
                if (result.citations.isEmpty()) Text(stringResource(R.string.search_empty))
                result.citations.forEach { citation ->
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(citation.excerpt)
                            CitationLink(citation, onOpenCitation)
                        }
                    }
                }
            }
        }
        if (history.isNotEmpty()) {
            Text(stringResource(R.string.search_history), style = MaterialTheme.typography.titleMedium)
            history.forEach { entry ->
                TextButton(onClick = {
                    query = entry.query
                    model.search(initialRequest.copy(query = entry.query))
                }) { Text(entry.query) }
            }
        }
    }
}
