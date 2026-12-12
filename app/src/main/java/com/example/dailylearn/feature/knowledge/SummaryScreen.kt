package com.example.dailylearn.feature.knowledge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.canResolve
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SummaryScreen(
    model: SummaryViewModel,
    documents: List<DocumentMetadata>,
    onOpenCitation: (Citation) -> Unit,
    onSaveToCollection: (Citation, String) -> Unit,
    onBack: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val language = if (locale.language == "vi") "vi" else "en"
    val available = documents.filter { it.indexStatus == IndexStatus.READY }
    val selected = available.firstOrNull { it.documentId == state.selectedDocumentId } ?: available.firstOrNull()
    var draftIndex by rememberSaveable(state.summaryId) { mutableStateOf<Int?>(null) }
    var draftSaved by rememberSaveable(state.summaryId) { mutableStateOf(false) }
    FeatureScreen(stringResource(R.string.summary_title), onBack) {
        Text(stringResource(R.string.summary_choose_source), style = MaterialTheme.typography.titleMedium)
        if (available.isEmpty()) Text(stringResource(R.string.summary_no_source))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            available.forEach { document ->
                FilterChip(
                    selected = selected?.documentId == document.documentId,
                    enabled = !state.generating && !state.saving,
                    onClick = { model.selectDocument(document.documentId) },
                    label = { Text(document.fileName) },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("short" to R.string.summary_preview_length_short, "medium" to R.string.summary_length_medium)
                .forEach { (length, label) ->
                    FilterChip(selected = state.length == length, enabled = !state.generating && !state.saving,
                        onClick = { model.setLength(length) }, label = { Text(stringResource(label)) })
                }
        }
        Button(
            enabled = selected != null && !state.generating && !state.saving,
            onClick = { selected?.let { model.generate(it, language) } },
        ) { Text(stringResource(R.string.summary_generate)) }
        if (state.generating) {
            CircularProgressIndicator()
            OutlinedButton(onClick = model::cancelGeneration) { Text(stringResource(R.string.cancel)) }
        }
        state.generationError?.let { StudyError(it) }
        if (state.saveFailed) Text(stringResource(R.string.summary_save_failed), color = MaterialTheme.colorScheme.error)
        if (draftSaved) Text(stringResource(R.string.summary_material_saved))
        if (state.loadFailed) {
            Text(stringResource(R.string.summary_load_failed), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = model::load) { Text(stringResource(R.string.planner_retry)) }
        }
        state.generated?.let { summary ->
            Text(stringResource(R.string.summary_result), style = MaterialTheme.typography.titleMedium)
            val source = documents.firstOrNull {
                it.documentId == summary.documentId && summary.documentVersion in 1..it.documentVersion
            }
            if (source == null) Text(stringResource(R.string.collection_source_unavailable), color = MaterialTheme.colorScheme.error)
            summary.segments.forEachIndexed { index, segment ->
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = segment.text, onValueChange = { model.editSegment(index, it) },
                            label = { Text(stringResource(R.string.summary_segment, index + 1)) },
                            enabled = !state.generating && !state.saving, modifier = Modifier.fillMaxWidth(),
                        )
                        segment.citations.forEach { citation ->
                            Text(citation.excerpt, style = MaterialTheme.typography.bodySmall)
                            if (source != null && source.canResolve(citation)) {
                                TextButton(onClick = { onOpenCitation(citation) }) {
                                    Text(stringResource(R.string.open_source_page, citation.pageNumber))
                                }
                            }
                        }
                        TextButton(
                            enabled = segment.text.isNotBlank() && segment.citations.isNotEmpty(),
                            onClick = { onSaveToCollection(segment.citations.first(), segment.text) },
                        ) { Text(stringResource(R.string.summary_to_collection)) }
                        TextButton(
                            enabled = segment.text.isNotBlank() && segment.citations.isNotEmpty() &&
                                !state.generating && !state.saving,
                            onClick = {
                                draftSaved = false
                                draftIndex = index
                            },
                        ) { Text(stringResource(R.string.summary_create_material)) }
                    }
                }
            }
            Button(
                enabled = !state.saving && !state.generating && !state.loadingVersions && !state.loadFailed &&
                    summary.segments.isNotEmpty() && summary.segments.all { it.text.isNotBlank() },
                onClick = model::save,
            ) { Text(stringResource(R.string.summary_save_version)) }
        }
        Text(stringResource(R.string.summary_versions), style = MaterialTheme.typography.titleMedium)
        if (state.loadingVersions || state.saving) CircularProgressIndicator()
        if (!state.loadingVersions && !state.loadFailed && state.versions.isEmpty()) {
            Text(stringResource(R.string.summary_no_versions))
        }
        state.versions.forEach { version ->
            val fileName = documents.firstOrNull {
                it.documentId == version.documentId && version.documentVersion in 1..it.documentVersion
            }?.fileName ?: version.documentId
            TextButton(enabled = !state.generating && !state.saving, onClick = { model.open(version) }) {
                Column {
                    Text(stringResource(R.string.summary_version_label, fileName, version.documentVersion, version.revision))
                    Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
                        .format(Date(version.createdAtMillis)), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    draftIndex?.let { index ->
        state.generated?.segments?.getOrNull(index)?.let { segment ->
            SummaryMaterialDraftDialog(
                segment,
                onDismiss = { draftIndex = null },
                onSaved = {
                    draftIndex = null
                    draftSaved = true
                },
            )
        }
    }
}
