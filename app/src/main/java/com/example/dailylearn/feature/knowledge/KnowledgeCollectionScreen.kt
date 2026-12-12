package com.example.dailylearn.feature.knowledge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.ui.FeatureScreen

@Composable
internal fun KnowledgeCollectionScreen(
    model: KnowledgeCollectionViewModel,
    documents: List<DocumentMetadata>,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    FeatureScreen(stringResource(R.string.collection_title), onBack) {
        if (state.loading) CircularProgressIndicator()
        if (state.loadFailed) {
            Text(stringResource(R.string.collection_load_failed), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = model::load) { Text(stringResource(R.string.planner_retry)) }
        }
        if (state.saveFailed && state.draftCitation == null) {
            Text(stringResource(R.string.collection_save_failed), color = MaterialTheme.colorScheme.error)
        }
        if (!state.loading && !state.loadFailed && state.notes.isEmpty()) Text(stringResource(R.string.collection_empty))
        state.notes.forEach { note ->
            val document = documents.firstOrNull {
                it.documentId == note.documentId && it.documentVersion == note.documentVersion &&
                    note.pageNumber in 1..it.pageCount
            }
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.collection_source, document?.fileName ?: note.documentId,
                            note.documentVersion, note.pageNumber),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    if (note.excerpt.isNotBlank()) Text(note.excerpt)
                    if (note.note.isNotBlank()) Text(note.note, style = MaterialTheme.typography.bodyLarge)
                    if (document == null) {
                        Text(stringResource(R.string.collection_source_unavailable), color = MaterialTheme.colorScheme.error)
                    } else {
                        TextButton(onClick = { onOpenCitation(note.citation()) }) {
                            Text(stringResource(R.string.open_source_page, note.pageNumber))
                        }
                    }
                    TextButton(enabled = !state.saving, onClick = { model.startEdit(note) }) {
                        Text(stringResource(R.string.collection_edit))
                    }
                    TextButton(enabled = !state.saving, onClick = { model.delete(note) }) {
                        Text(stringResource(R.string.collection_delete))
                    }
                }
            }
        }
    }
}

@Composable
internal fun KnowledgeNoteDialog(model: KnowledgeCollectionViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val citation = state.draftCitation ?: return
    AlertDialog(
        onDismissRequest = model::dismiss,
        title = { Text(stringResource(if (state.editingNote == null) R.string.collection_add else R.string.collection_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (citation.excerpt.isNotBlank()) Text(citation.excerpt)
                OutlinedTextField(
                    value = state.draftText,
                    onValueChange = model::setDraft,
                    label = { Text(stringResource(R.string.collection_note)) },
                    enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.saveFailed) Text(stringResource(R.string.collection_save_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !state.saving && (state.editingNote != null || state.draftText.isNotBlank() || citation.excerpt.isNotBlank()),
                onClick = model::save,
            ) { Text(stringResource(R.string.collection_save)) }
        },
        dismissButton = {
            TextButton(enabled = !state.saving, onClick = model::dismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
