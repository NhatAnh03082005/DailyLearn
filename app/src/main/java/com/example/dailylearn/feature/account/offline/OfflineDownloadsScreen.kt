package com.example.dailylearn.feature.account.offline

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.account.data.OfflineStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OfflineDownloadsScreen(
    model: OfflineDownloadsViewModel,
    onOpen: (OfflineItem) -> Unit,
    onBack: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    FeatureScreen(stringResource(R.string.offline_title), onBack) {
        Text(stringResource(R.string.offline_intro))
        if (state.isWorking) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { StudyError(it) }
        when {
            state.isLoading -> CircularProgressIndicator()
            state.groups.isEmpty() -> Text(stringResource(R.string.offline_empty))
            else -> {
                Text(
                    stringResource(R.string.offline_total, Formatter.formatShortFileSize(context, state.totalBytes)),
                    style = MaterialTheme.typography.titleMedium,
                )
                state.groups.forEach { group ->
                    Text(
                        stringResource(
                            R.string.offline_group, group.workspaceName,
                            Formatter.formatShortFileSize(context, group.totalBytes),
                        ),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    group.items.forEach { item ->
                        val entry = item.entry
                        ElevatedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(entry.fileName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(
                                        R.string.library_document_details, entry.documentVersion, entry.pageCount,
                                        Formatter.formatShortFileSize(context, entry.fileSizeBytes),
                                    )
                                )
                                Text(
                                    stringResource(
                                        when (entry.status) {
                                            OfflineStatus.DOWNLOADING -> R.string.offline_status_downloading
                                            OfflineStatus.READY -> R.string.offline_status_ready
                                            OfflineStatus.FAILED -> R.string.offline_status_failed
                                        }
                                    ),
                                    color = if (entry.status == OfflineStatus.FAILED) MaterialTheme.colorScheme.error else
                                        MaterialTheme.colorScheme.primary,
                                )
                                if (entry.status == OfflineStatus.DOWNLOADING) LinearProgressIndicator(Modifier.fillMaxWidth())
                                entry.failureCode?.let { code ->
                                    ErrorCode.entries.firstOrNull { it.name == code }?.let { StudyError(it) }
                                }
                                if (item.hasUpdate) {
                                    Text(
                                        stringResource(
                                            R.string.offline_update_available, requireNotNull(item.latest).metadata.documentVersion
                                        )
                                    )
                                }
                                if (item.isSourceRemoved) Text(stringResource(R.string.offline_source_removed))
                                if (!item.isInActiveWorkspace) Text(stringResource(R.string.offline_other_workspace))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (entry.status == OfflineStatus.READY && item.isInActiveWorkspace) {
                                        TextButton(onClick = { onOpen(item) }) { Text(stringResource(R.string.library_open)) }
                                    }
                                    if (entry.status == OfflineStatus.FAILED) {
                                        TextButton(onClick = { model.onRetry(item) }, enabled = !state.isWorking) {
                                            Text(stringResource(R.string.account_retry))
                                        }
                                    }
                                    if (item.hasUpdate) {
                                        TextButton(onClick = { model.onUpdate(item) }, enabled = !state.isWorking) {
                                            Text(stringResource(R.string.offline_update))
                                        }
                                    }
                                    TextButton(onClick = { model.onRemove(item) }, enabled = !state.isWorking) {
                                        Text(stringResource(R.string.library_remove_offline))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
