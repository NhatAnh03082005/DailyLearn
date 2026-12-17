package com.example.dailylearn.feature.knowledge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.data.SearchRequest
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyGlyph
import com.example.dailylearn.core.ui.StudyIcon
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudySection
import com.example.dailylearn.core.ui.StudyError

@Composable
internal fun KnowledgeScreen(
    model: KnowledgeViewModel,
    initialRequest: SearchRequest,
    documents: List<DocumentMetadata>,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
    onOpenPlanner: () -> Unit,
    onOpenSummaryPreview: () -> Unit,
    onOpenSummary: () -> Unit,
    onOpenTreePreview: () -> Unit,
    onOpenTree: () -> Unit,
    onOpenCollection: () -> Unit,
    onSaveCitation: (Citation) -> Unit,
    onOpenIndexManagement: (() -> Unit)? = null,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val history by model.history.collectAsStateWithLifecycle()
    val historyError by model.historyError.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf(initialRequest.query) }
    var selectedDocumentId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeDocumentId = selectedDocumentId?.takeIf { id -> documents.any { it.documentId == id } }
    val searchDocuments = activeDocumentId?.let(::listOf) ?: initialRequest.documentIds
    val focus = LocalFocusManager.current
    fun runSearch() {
        focus.clearFocus()
        model.search(initialRequest.copy(query = query, documentIds = searchDocuments))
    }
    FeatureScreen(stringResource(R.string.feature_knowledge), onBack) {
        StudyPanel {
            Text(stringResource(R.string.search_guide), color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.search_query)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { StudyIcon(StudyGlyph.SEARCH) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) runSearch() }),
            )
            if (documents.size > 1) {
                Text(stringResource(R.string.search_filter), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activeDocumentId == null,
                        onClick = { selectedDocumentId = null },
                        label = { Text(stringResource(R.string.search_all_documents)) },
                    )
                    documents.forEach { document ->
                        FilterChip(
                            selected = activeDocumentId == document.documentId,
                            onClick = { selectedDocumentId = document.documentId },
                            label = { Text(document.fileName) },
                        )
                    }
                }
            }
            Button(onClick = ::runSearch, enabled = query.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.search))
            }
        }
        if (historyError) {
            Text(stringResource(R.string.search_history_error), color = MaterialTheme.colorScheme.error)
        }
        when (val result = state) {
            SearchState.Idle -> Unit
            SearchState.Loading -> CircularProgressIndicator()
            is SearchState.Failed -> StudyError(result.error)
            is SearchState.Results -> {
                if (result.citations.isEmpty()) {
                    StudyPanel { Text(stringResource(R.string.search_empty)) }
                } else {
                    StudySection(stringResource(R.string.search_results_heading))
                }
                result.citations.forEach { citation ->
                    StudyPanel {
                        Text(citation.excerpt, style = MaterialTheme.typography.bodyLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CitationLink(citation, onOpenCitation)
                            TextButton(onClick = { onSaveCitation(citation) }) {
                                Text(stringResource(R.string.collection_add))
                            }
                        }
                    }
                }
            }
        }
        if (history.isNotEmpty()) {
            StudySection(stringResource(R.string.search_history))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                history.forEach { entry ->
                    OutlinedButton(onClick = {
                        query = entry.query
                        model.search(initialRequest.copy(query = entry.query, documentIds = searchDocuments))
                    }) { Text(entry.query) }
                }
            }
        }
        StudyPanel {
            StudySection(stringResource(R.string.search_tools_heading))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenSummary) { Text(stringResource(R.string.summary_title)) }
                OutlinedButton(onClick = onOpenTree) { Text(stringResource(R.string.tree_title)) }
                OutlinedButton(onClick = onOpenCollection) { Text(stringResource(R.string.collection_title)) }
                OutlinedButton(onClick = onOpenPlanner) { Text(stringResource(R.string.planner_title)) }
            }
            Text(stringResource(R.string.search_previews_heading), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpenSummaryPreview) { Text(stringResource(R.string.summary_preview_title)) }
                TextButton(onClick = onOpenTreePreview) { Text(stringResource(R.string.tree_preview_title)) }
                if (onOpenIndexManagement != null) {
                    TextButton(onClick = onOpenIndexManagement) { Text(stringResource(R.string.index_management)) }
                }
            }
        }
    }
}
