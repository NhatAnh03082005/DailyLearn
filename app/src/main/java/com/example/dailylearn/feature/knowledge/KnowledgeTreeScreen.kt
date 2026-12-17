package com.example.dailylearn.feature.knowledge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.canResolve
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyPanel

@Composable
internal fun KnowledgeTreeScreen(
    model: KnowledgeTreeViewModel,
    documents: List<DocumentMetadata>,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
    savedNotes: List<KnowledgeNote>,
    onOpenMap: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    FeatureScreen(stringResource(R.string.tree_title), onBack) {
        StudyPanel {
            Text(stringResource(R.string.tree_start_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !state.loading && !state.saving && !state.loadFailed, onClick = { model.create() }) {
                    Text(stringResource(R.string.tree_add_root))
                }
                androidx.compose.material3.OutlinedButton(onClick = onOpenMap, enabled = state.topics.isNotEmpty()) {
                    Text(stringResource(R.string.tree_open_map))
                }
            }
        }
        if (state.loading || state.saving) CircularProgressIndicator()
        if (state.loadFailed) {
            Text(stringResource(R.string.tree_load_error), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = model::load) { Text(stringResource(R.string.planner_retry)) }
        }
        if (state.saveFailed && !state.editing) Text(stringResource(R.string.tree_save_error), color = MaterialTheme.colorScheme.error)
        if (state.deleteBlocked) Text(stringResource(R.string.tree_delete_blocked), color = MaterialTheme.colorScheme.error)
        if (!state.loading && !state.loadFailed && state.topics.isEmpty()) Text(stringResource(R.string.tree_empty))

        @Composable fun TopicBranch(parentId: String?, depth: Int) {
            state.topics.filter { it.parentId == parentId }.forEach { topic ->
                val citation = topic.citation()
                val document = documents.firstOrNull { citation != null && it.canResolve(citation) }
                ElevatedCard(Modifier.fillMaxWidth().padding(start = (depth.coerceAtMost(4) * 16).dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(topic.title, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(if (topic.completed) R.string.tree_completed else R.string.tree_not_completed))
                        if (topic.documentId != null) {
                            if (document == null) {
                                Text(stringResource(R.string.collection_source_unavailable), color = MaterialTheme.colorScheme.error)
                            } else {
                                Text(stringResource(R.string.collection_source, document.fileName,
                                    topic.documentVersion ?: 0, topic.pageNumber ?: 0))
                                TextButton(onClick = { topic.citation()?.let(onOpenCitation) }) {
                                    Text(stringResource(R.string.open_source_page, topic.pageNumber ?: 0))
                                }
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(enabled = !state.saving, onClick = { model.create(topic.id) }) {
                                Text(stringResource(R.string.tree_add_child))
                            }
                            TextButton(enabled = !state.saving, onClick = { model.edit(topic) }) {
                                Text(stringResource(R.string.tree_edit))
                            }
                            TextButton(enabled = !state.saving, onClick = { model.toggle(topic) }) {
                                Text(stringResource(if (topic.completed) R.string.tree_mark_incomplete else R.string.tree_mark_complete))
                            }
                            TextButton(enabled = !state.saving, onClick = { model.move(topic, -1) }) {
                                Text(stringResource(R.string.tree_move_up))
                            }
                            TextButton(enabled = !state.saving, onClick = { model.move(topic, 1) }) {
                                Text(stringResource(R.string.tree_move_down))
                            }
                            TextButton(enabled = !state.saving, onClick = { model.delete(topic) }) {
                                Text(stringResource(R.string.tree_delete))
                            }
                        }
                    }
                }
                TopicBranch(topic.id, depth + 1)
            }
        }
        TopicBranch(null, 0)
    }
    if (state.editing) KnowledgeTopicDialog(state, documents, savedNotes, model)
}

@Composable
private fun KnowledgeTopicDialog(
    state: KnowledgeTreeState,
    documents: List<DocumentMetadata>,
    savedNotes: List<KnowledgeNote>,
    model: KnowledgeTreeViewModel,
) {
    val draft = state.draft ?: return
    val existing = state.topics.firstOrNull { it.id == draft.id }
    val page = state.pageText.toIntOrNull()
    val document = documents.firstOrNull {
        it.documentId == draft.documentId && draft.documentVersion != null &&
            draft.documentVersion in 1..it.documentVersion
    }
    val keepingSavedSource = existing != null && existing.documentId == draft.documentId &&
        existing.documentVersion == draft.documentVersion && existing.pageNumber == page
    val pageValid = draft.documentId == null || keepingSavedSource || (
        document != null && page != null && page > 0 &&
            (draft.documentVersion != document.documentVersion || page <= document.pageCount)
        )
    val sourcePages = savedNotes.mapNotNull { note ->
        val source = documents.firstOrNull { it.canResolve(note.citation()) } ?: return@mapNotNull null
        note to source
    }.distinctBy { (note, _) ->
        Triple(note.documentId, note.documentVersion, note.pageNumber)
    }
    val excludedParents = mutableSetOf(draft.id)
    var changed: Boolean
    do {
        changed = false
        state.topics.forEach { topic ->
            if (topic.parentId in excludedParents && excludedParents.add(topic.id)) changed = true
        }
    } while (changed)
    AlertDialog(
        onDismissRequest = model::dismiss,
        title = { Text(stringResource(if (existing != null) R.string.tree_edit else R.string.tree_add_root)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = draft.title, onValueChange = model::title,
                    label = { Text(stringResource(R.string.tree_topic_name)) }, enabled = !state.saving)
                Text(stringResource(R.string.tree_prerequisite), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = draft.parentId == null, onClick = { model.parent(null) },
                        label = { Text(stringResource(R.string.tree_none)) })
                    state.topics.filter { it.id !in excludedParents }.forEach { parent ->
                        FilterChip(selected = draft.parentId == parent.id, onClick = { model.parent(parent.id) },
                            label = { Text(parent.title) })
                    }
                }
                Text(stringResource(R.string.tree_material), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = draft.documentId == null, onClick = { model.material(null, null) },
                        label = { Text(stringResource(R.string.tree_none)) })
                    documents.forEach { item ->
                        FilterChip(selected = draft.documentId == item.documentId && draft.documentVersion == item.documentVersion,
                            onClick = { model.material(item.documentId, item.documentVersion) }, label = { Text(item.fileName) })
                    }
                }
                if (sourcePages.isNotEmpty()) {
                    Text(stringResource(R.string.tree_saved_sources), style = MaterialTheme.typography.titleSmall)
                    sourcePages.forEach { (note, source) ->
                        val selected = draft.documentId == note.documentId &&
                            draft.documentVersion == note.documentVersion && page == note.pageNumber
                        FilterChip(
                            selected = selected,
                            enabled = !state.saving,
                            onClick = { model.material(note.citation()) },
                            label = {
                                Column {
                                    Text(stringResource(R.string.collection_source, source.fileName,
                                        note.documentVersion, note.pageNumber))
                                    val description = note.note.ifBlank { note.excerpt }
                                    if (description.isNotBlank()) {
                                        Text(description, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            },
                        )
                    }
                }
                if (draft.documentId != null) {
                    if (document == null) Text(stringResource(R.string.collection_source_unavailable), color = MaterialTheme.colorScheme.error)
                    if (document != null && document.documentVersion != draft.documentVersion) {
                        Text(stringResource(R.string.tree_saved_version, draft.documentVersion ?: 0))
                    }
                    OutlinedTextField(value = state.pageText, onValueChange = model::page,
                        label = { Text(stringResource(R.string.tree_page_number)) }, isError = !pageValid,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                        singleLine = true)
                }
                if (state.saveFailed) Text(stringResource(R.string.tree_save_error), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(enabled = !state.saving && draft.title.isNotBlank() && pageValid, onClick = model::save) {
                Text(stringResource(R.string.collection_save))
            }
        },
        dismissButton = {
            TextButton(enabled = !state.saving, onClick = model::dismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
