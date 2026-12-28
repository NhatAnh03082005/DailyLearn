package com.example.dailylearn.feature.account.library

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudySection
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.account.data.NameError
import com.example.dailylearn.feature.account.data.OfflineStatus
import java.text.DateFormat
import java.util.Date

internal data class LibraryLinks(
    val onOpenProfile: () -> Unit,
    val onOpenScan: () -> Unit,
    val onOpenOffline: () -> Unit,
    val onOpenSeminarIndex: (() -> Unit)? = null,
    val onOpenPrivateSearch: (() -> Unit)? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryScreen(
    model: LibraryViewModel,
    workspaceName: String,
    displayName: String,
    isEmailVerified: Boolean,
    sampleDocuments: List<DocumentMetadata>,
    links: LibraryLinks,
    onOpenDocument: (documentId: String, version: Int) -> Unit,
    onOpenSample: (DocumentMetadata) -> Unit,
    onBack: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    var replacingId by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val replacing = replacingId?.let { id -> state.documents.firstOrNull { it.documentId == id } }
        replacingId = null
        if (uri != null) model.onUpload(uri, replacing)
    }
    val pickFile = { picker.launch(arrayOf(LibraryValidation.MIME_PDF, LibraryValidation.MIME_TEXT)) }

    FeatureScreen(stringResource(R.string.library_title), onBack) {
        Text(workspaceName, style = MaterialTheme.typography.headlineSmall)
        if (!isEmailVerified) {
            Text(stringResource(R.string.account_unverified_banner), color = MaterialTheme.colorScheme.error)
        }
        StudyPanel {
            StudySection(stringResource(R.string.library_add_heading), stringResource(R.string.library_add_description))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { replacingId = null; pickFile() }, enabled = !state.isWorking) {
                    Text(stringResource(R.string.library_upload))
                }
                OutlinedButton(onClick = links.onOpenScan) { Text(stringResource(R.string.library_scan)) }
                links.onOpenPrivateSearch?.let { open ->
                    OutlinedButton(onClick = open) { Text(stringResource(R.string.library_private_search)) }
                }
            }
            Text(
                stringResource(R.string.library_upload_rules),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.isWorking) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { code ->
            if (code == com.example.dailylearn.core.data.ErrorCode.INVALID_INPUT) {
                Text(stringResource(R.string.library_invalid_file), color = MaterialTheme.colorScheme.error)
            } else {
                StudyError(code)
            }
        }
        state.message?.let { Text(stringResource(it.text())) }

        Row(
            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) { StudySection(stringResource(R.string.library_folders_heading)) }
            TextButton(onClick = model::onStartCreateFolder, enabled = !state.isWorking) {
                Text(stringResource(R.string.library_new_folder))
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.filter == LibraryFilter.All,
                onClick = { model.onFilterSelected(LibraryFilter.All) },
                label = { Text(stringResource(R.string.library_filter_all)) },
            )
            FilterChip(
                selected = state.filter == LibraryFilter.Unfiled,
                onClick = { model.onFilterSelected(LibraryFilter.Unfiled) },
                label = { Text(stringResource(R.string.library_filter_unfiled)) },
            )
            state.folders.forEach { folder ->
                FilterChip(
                    selected = state.filter == LibraryFilter.Folder(folder.folderId),
                    onClick = { model.onFilterSelected(LibraryFilter.Folder(folder.folderId)) },
                    label = { Text(folder.name) },
                )
            }
            FilterChip(
                selected = state.filter == LibraryFilter.Trash,
                onClick = { model.onFilterSelected(LibraryFilter.Trash) },
                label = { Text(stringResource(R.string.library_filter_trash)) },
            )
        }
        state.selectedFolder?.let { folder ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { model.onStartRenameFolder(folder) }) {
                    Text(stringResource(R.string.library_rename_folder))
                }
                TextButton(onClick = { model.onDeleteFolder(folder) }, enabled = !state.isWorking) {
                    Text(stringResource(R.string.library_delete_folder))
                }
            }
        }

        if (state.filter != LibraryFilter.Trash) StudySection(stringResource(R.string.library_documents_heading))
        when {
            state.isLoading -> CircularProgressIndicator()
            state.loadError != null -> {
                StudyError(requireNotNull(state.loadError))
                Button(onClick = model::retry) { Text(stringResource(R.string.account_retry)) }
            }
            state.visibleDocuments.isEmpty() -> StudyPanel {
                Text(stringResource(if (state.filter == LibraryFilter.Trash) R.string.library_trash_empty else R.string.library_empty))
            }
            else -> state.visibleDocuments.forEach { document ->
                DocumentCard(
                    document = document,
                    state = state,
                    onOpen = { onOpenDocument(document.documentId, document.metadata.documentVersion) },
                    onOpenVersion = { onOpenDocument(document.documentId, it) },
                    onReplace = { replacingId = document.documentId; pickFile() },
                    model = model,
                )
            }
        }
        if (state.filter == LibraryFilter.All && sampleDocuments.isNotEmpty()) {
            StudySection(stringResource(R.string.library_samples))
            sampleDocuments.forEach { sample ->
                StudyPanel {
                    Text(sample.fileName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.document_details, sample.documentVersion, sample.pageCount),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = { onOpenSample(sample) }) { Text(stringResource(R.string.open_pdf)) }
                }
            }
        }
        StudyPanel {
            StudySection(stringResource(R.string.library_manage_heading))
            Text(
                stringResource(R.string.library_signed_in_as, displayName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = links.onOpenProfile) { Text(stringResource(R.string.library_profile)) }
                TextButton(onClick = links.onOpenOffline) { Text(stringResource(R.string.library_offline)) }
                links.onOpenSeminarIndex?.let { open ->
                    TextButton(onClick = open) { Text(stringResource(R.string.library_seminar_index)) }
                }
            }
        }
    }

    state.folderDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = model::onDismissFolderDraft,
            title = {
                Text(stringResource(if (draft.folderId == null) R.string.library_new_folder else R.string.library_rename_folder))
            },
            text = {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = model::onFolderNameChanged,
                    label = { Text(stringResource(R.string.library_folder_name)) },
                    isError = draft.error != null,
                    supportingText = draft.error?.let { { Text(stringResource(it.message())) } },
                    singleLine = true,
                )
            },
            confirmButton = { TextButton(onClick = model::onSaveFolder) { Text(stringResource(R.string.account_save)) } },
            dismissButton = { TextButton(onClick = model::onDismissFolderDraft) { Text(stringResource(R.string.account_cancel)) } },
        )
    }
    state.movingDocumentId?.let {
        AlertDialog(
            onDismissRequest = model::onDismissMove,
            title = { Text(stringResource(R.string.library_move_title)) },
            text = {
                Column {
                    TextButton(onClick = { model.onMoveTo(null) }) { Text(stringResource(R.string.library_filter_unfiled)) }
                    state.folders.forEach { folder ->
                        TextButton(onClick = { model.onMoveTo(folder.folderId) }) { Text(folder.name) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = model::onDismissMove) { Text(stringResource(R.string.account_cancel)) } },
        )
    }
    state.confirmDeleteId?.let { documentId ->
        val name = state.documents.firstOrNull { it.documentId == documentId }?.metadata?.fileName.orEmpty()
        AlertDialog(
            onDismissRequest = model::onDismissDelete,
            title = { Text(stringResource(R.string.library_delete_forever_title)) },
            text = { Text(stringResource(R.string.library_delete_forever_body, name)) },
            confirmButton = {
                TextButton(onClick = model::onConfirmDeletePermanently) {
                    Text(stringResource(R.string.library_delete_forever))
                }
            },
            dismissButton = { TextButton(onClick = model::onDismissDelete) { Text(stringResource(R.string.account_cancel)) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocumentCard(
    document: LibraryDocument,
    state: LibraryUiState,
    onOpen: () -> Unit,
    onOpenVersion: (Int) -> Unit,
    onReplace: () -> Unit,
    model: LibraryViewModel,
) {
    val context = LocalContext.current
    val metadata = document.metadata
    val failedLocally = document.documentId in state.failedUploads
    val status = if (failedLocally) UploadStatus.FAILED else metadata.uploadStatus
    val offline = state.offline[document.documentId]
    val showIndex = model.isIndexAvailable && !document.isDeleted && document.pendingVersion == null &&
        status == UploadStatus.UPLOADED && metadata.mimeType == LibraryValidation.MIME_PDF
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(metadata.fileName, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(
                    R.string.library_document_details, metadata.documentVersion, metadata.pageCount,
                    Formatter.formatShortFileSize(context, document.fileSizeBytes),
                )
            )
            if (document.origin == DocumentOrigin.SCAN) Text(stringResource(R.string.library_scanned))
            folderName(document, state)?.let { Text(stringResource(R.string.library_in_folder, it)) }
            if (status != UploadStatus.UPLOADED || document.pendingVersion != null) {
                val label = when (status) {
                    UploadStatus.QUEUED -> R.string.library_status_queued
                    UploadStatus.UPLOADING -> R.string.library_status_uploading
                    UploadStatus.FAILED -> R.string.library_status_failed
                    UploadStatus.UPLOADED -> R.string.library_status_uploaded
                }
                Text(
                    if (document.pendingVersion != null) {
                        stringResource(R.string.library_status_new_version, document.pendingVersion, stringResource(label))
                    } else {
                        stringResource(label)
                    },
                    color = if (status == UploadStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                )
                state.uploadProgress[document.documentId]?.let { progress ->
                    LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
                }
            }
            if (showIndex) {
                val indexStatus = when (metadata.indexStatus) {
                    IndexStatus.PENDING -> R.string.library_index_pending
                    IndexStatus.INDEXING -> R.string.index_processing
                    IndexStatus.READY -> R.string.index_ready
                    IndexStatus.FAILED -> R.string.index_failed
                    IndexStatus.STALE -> R.string.index_stale
                }
                Text(stringResource(indexStatus))
            }
            offline?.let { entry ->
                Text(
                    stringResource(
                        when {
                            entry.status == OfflineStatus.DOWNLOADING -> R.string.offline_status_downloading
                            entry.status == OfflineStatus.FAILED -> R.string.offline_status_failed
                            entry.documentVersion != metadata.documentVersion -> R.string.offline_status_outdated
                            else -> R.string.offline_status_ready
                        }
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (document.isDeleted) {
                    TextButton(onClick = { model.onRestore(document) }, enabled = !state.isWorking) {
                        Text(stringResource(R.string.library_restore))
                    }
                    TextButton(onClick = { model.onRequestDeletePermanently(document) }, enabled = !state.isWorking) {
                        Text(stringResource(R.string.library_delete_forever))
                    }
                } else {
                    if (document.isReadable) {
                        Button(onClick = onOpen) { Text(stringResource(R.string.library_open)) }
                    }
                    if (showIndex && metadata.indexStatus != IndexStatus.READY) {
                        TextButton(onClick = { model.onPrepareIndex(document) }, enabled = !state.isWorking) {
                            Text(stringResource(
                                if (metadata.indexStatus == IndexStatus.PENDING) R.string.library_index_start
                                else R.string.index_rebuild,
                            ))
                        }
                    }
                    TextButton(onClick = { model.onStartMove(document) }, enabled = !state.isWorking) {
                        Text(stringResource(R.string.library_move))
                    }
                    if (status == UploadStatus.FAILED && failedLocally) {
                        TextButton(onClick = { model.onRetryUpload(document) }, enabled = !state.isWorking) {
                            Text(stringResource(R.string.library_retry_upload))
                        }
                    }
                    if (document.isReadable) {
                        if (offline == null || offline.documentVersion != metadata.documentVersion ||
                            offline.status == OfflineStatus.FAILED
                        ) {
                            TextButton(onClick = { model.onDownloadOffline(document) }, enabled = !state.isWorking) {
                                Text(stringResource(R.string.library_download_offline))
                            }
                        } else {
                            TextButton(onClick = { model.onRemoveOffline(document) }, enabled = !state.isWorking) {
                                Text(stringResource(R.string.library_remove_offline))
                            }
                        }
                    }
                    if (document.pendingVersion == null && metadata.uploadStatus == UploadStatus.UPLOADED) {
                        TextButton(onClick = onReplace, enabled = !state.isWorking) {
                            Text(stringResource(R.string.library_replace))
                        }
                    }
                    TextButton(onClick = { model.onToggleVersions(document) }) {
                        Text(stringResource(R.string.library_versions))
                    }
                    TextButton(
                        onClick = { model.onMoveToTrash(document) },
                        enabled = !state.isWorking,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.library_delete))
                    }
                }
            }
            if (state.versionsFor == document.documentId) {
                HorizontalDivider()
                if (state.versions.isEmpty()) Text(stringResource(R.string.library_versions_empty))
                state.versions.forEach { version ->
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(
                                R.string.library_version_row, version.version, version.pageCount,
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(Date(version.uploadedAtMillis)),
                            ),
                            modifier = Modifier.padding(top = 12.dp),
                        )
                        TextButton(onClick = { onOpenVersion(version.version) }) {
                            Text(stringResource(R.string.library_open_version, version.version))
                        }
                    }
                }
            }
        }
    }
}

private fun folderName(document: LibraryDocument, state: LibraryUiState): String? =
    document.folderId?.let { id -> state.folders.firstOrNull { it.folderId == id }?.name }

@StringRes
private fun LibraryMessage.text(): Int = when (this) {
    LibraryMessage.UPLOAD_QUEUED -> R.string.library_message_queued
    LibraryMessage.FOLDER_SAVED -> R.string.library_message_folder_saved
    LibraryMessage.MOVED_TO_TRASH -> R.string.library_message_trashed
    LibraryMessage.RESTORED -> R.string.library_message_restored
    LibraryMessage.DELETED -> R.string.library_message_deleted
    LibraryMessage.DOWNLOAD_STARTED -> R.string.library_message_download
}

@StringRes
internal fun NameError.message(): Int = when (this) {
    NameError.REQUIRED -> R.string.account_field_required
    NameError.TOO_LONG -> R.string.account_field_too_long
    NameError.DUPLICATE -> R.string.account_name_duplicate
}
