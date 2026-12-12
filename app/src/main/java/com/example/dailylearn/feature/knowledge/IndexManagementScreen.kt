package com.example.dailylearn.feature.knowledge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError

@Composable
internal fun IndexManagementScreen(
    documents: List<DocumentMetadata>,
    busy: Boolean,
    error: ErrorCode?,
    onRefresh: () -> Unit,
    onSetIndexed: (DocumentMetadata, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf<IndexStatus?>(null) }
    val visible = documents.filter { selected == null || it.indexStatus == selected }
    FeatureScreen(stringResource(R.string.index_management), onBack) {
        OutlinedButton(enabled = !busy, onClick = onRefresh) { Text(stringResource(R.string.index_refresh)) }
        if (busy) CircularProgressIndicator()
        error?.let { StudyError(it) }
        Text(stringResource(R.string.index_filter), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = selected == null, onClick = { selected = null },
                label = { Text(stringResource(R.string.index_all)) })
            IndexStatus.entries.forEach { status ->
                FilterChip(selected = selected == status, onClick = { selected = status },
                    label = { Text(stringResource(status.label())) })
            }
        }
        if (visible.isEmpty() && !busy) Text(stringResource(R.string.index_empty))
        visible.forEach { document ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(document.fileName, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.document_details, document.documentVersion, document.pageCount))
                    Text(stringResource(document.indexStatus.label()))
                    if (document.indexStatus == IndexStatus.READY || document.indexStatus == IndexStatus.STALE) {
                        TextButton(enabled = !busy, onClick = { onSetIndexed(document, false) }) {
                            Text(stringResource(R.string.index_remove))
                        }
                    }
                    TextButton(enabled = !busy && document.indexStatus != IndexStatus.INDEXING,
                        onClick = { onSetIndexed(document, true) }) {
                        Text(stringResource(R.string.index_rebuild))
                    }
                }
            }
        }
    }
}

private fun IndexStatus.label(): Int = when (this) {
    IndexStatus.PENDING -> R.string.index_removed
    IndexStatus.INDEXING -> R.string.index_processing
    IndexStatus.READY -> R.string.index_ready
    IndexStatus.FAILED -> R.string.index_failed
    IndexStatus.STALE -> R.string.index_stale
}
