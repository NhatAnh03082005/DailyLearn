package com.example.dailylearn.feature.account.sync.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.domain.repository.StudySync
import com.example.dailylearn.core.domain.repository.SyncConflict
import com.example.dailylearn.core.domain.repository.SyncSummary
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.core.ui.StudyPanel
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal class SyncViewModel(private val session: StudySession, private val sync: StudySync) : ViewModel() {
    val state = sync.observe(session).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun syncNow() = sync.request(session)

    fun resolve(conflict: SyncConflict, keepItemId: String?) {
        viewModelScope.launch { sync.resolve(session, conflict.conflictId, keepItemId) }
    }
}

/** F-TK04 status on the profile screen (MH-TK04). */
@Composable
internal fun SyncPanel(model: SyncViewModel) {
    val summary by model.state.collectAsStateWithLifecycle()
    HorizontalDivider()
    Text(stringResource(R.string.sync_title), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.sync_description))
    summary?.let { SyncStatusText(it) }
    OutlinedButton(onClick = model::syncNow) { Text(stringResource(R.string.sync_now)) }
    summary?.conflicts?.forEach { ConflictPanel(it, model::resolve) }
}

@Composable
private fun SyncStatusText(summary: SyncSummary) {
    val count = summary.pendingCount
    Text(
        if (count == 0) stringResource(R.string.sync_up_to_date) else pluralStringResource(R.plurals.sync_pending, count, count),
        style = MaterialTheme.typography.titleMedium,
    )
    summary.lastSyncedAtMillis?.let {
        val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it))
        Text(stringResource(R.string.sync_last, time))
    }
    when (val error = summary.lastError) {
        null -> Unit
        ErrorCode.INVALID_INPUT -> Text(stringResource(R.string.sync_too_large), color = MaterialTheme.colorScheme.error)
        else -> StudyError(error)
    }
}

@Composable
private fun ConflictPanel(conflict: SyncConflict, resolve: (SyncConflict, String?) -> Unit) {
    StudyPanel {
        Text(stringResource(R.string.sync_conflict_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.sync_conflict_description))
        listOf(R.string.sync_this_device to conflict.local, R.string.sync_other_device to conflict.remote).forEach { (label, version) ->
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
            Text(version.text)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton({ resolve(conflict, conflict.local.itemId) }) { Text(stringResource(R.string.sync_keep_this)) }
            TextButton({ resolve(conflict, conflict.remote.itemId) }) { Text(stringResource(R.string.sync_keep_other)) }
            TextButton({ resolve(conflict, null) }) { Text(stringResource(R.string.sync_keep_both)) }
        }
    }
}
