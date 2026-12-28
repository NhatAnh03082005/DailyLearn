package com.example.dailylearn.feature.account.reader.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.dailylearn.R
import com.example.dailylearn.feature.account.reader.domain.ReaderNotePage
import com.example.dailylearn.feature.account.reader.domain.ReaderNotes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ReaderNoteEditor(notes: ReaderNotes, page: ReaderNotePage, onDismiss: () -> Unit) {
    var text by remember(page) { mutableStateOf<String?>(null) }
    var failure by remember(page) { mutableStateOf(false) }
    var saving by remember(page) { mutableStateOf(false) }
    var reload by remember(page) { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(page, reload) {
        failure = false
        try {
            text = notes.load(page).orEmpty()
        } catch (canceled: CancellationException) {
            throw canceled
        } catch (_: Exception) {
            failure = true
        }
    }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(R.string.reader_note_title, page.pageNumber)) },
        text = {
            Column {
                val value = text
                when {
                    value != null -> OutlinedTextField(
                        value = value,
                        onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.reader_note_label)) },
                        enabled = !saving,
                        minLines = 3,
                    )
                    !failure -> CircularProgressIndicator()
                }
                if (failure) Text(stringResource(R.string.reader_note_error))
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && (text != null || failure),
                onClick = {
                    val value = text
                    if (value == null) {
                        reload += 1
                    } else {
                        saving = true
                        failure = false
                        scope.launch {
                            try {
                                if (value.isBlank()) notes.delete(page) else notes.save(page, value)
                                onDismiss()
                            } catch (canceled: CancellationException) {
                                throw canceled
                            } catch (_: Exception) {
                                failure = true
                            } finally {
                                saving = false
                            }
                        }
                    }
                },
            ) {
                Text(stringResource(if (text == null) R.string.account_retry else R.string.reader_note_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(R.string.reader_note_close))
            }
        },
    )
}
