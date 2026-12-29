package com.example.dailylearn.feature.practice.presentation

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.StudyError
import kotlinx.coroutines.launch

@Composable
private fun Close(onClose: () -> Unit) {
    TextButton(onClose) { Text(stringResource(R.string.back)) }
}

@Composable
internal fun PracticeError(code: ErrorCode, close: () -> Unit) {
    AlertDialog(close, { Close(close) }, text = { StudyError(code) })
}

@Composable
internal fun SourceCardDialog(load: suspend () -> Pair<String, String>?, close: () -> Unit) {
    var loading by remember { mutableStateOf(true) }
    var card by remember { mutableStateOf<Pair<String, String>?>(null) }
    var error by remember { mutableStateOf<ErrorCode?>(null) }
    LaunchedEffect(Unit) {
        try {
            card = load()
        } catch (failure: StudyDataException) {
            error = failure.code
        } finally {
            loading = false
        }
    }
    AlertDialog(close, { Close(close) },
        title = { Text(stringResource(R.string.practice_source)) },
        text = {
            val current = card
            when {
                loading -> CircularProgressIndicator()
                error != null -> StudyError(requireNotNull(error))
                current == null -> Text(stringResource(R.string.practice_deleted))
                else -> Text("${current.first}\n\n${current.second}", Modifier.verticalScroll(rememberScrollState()))
            }
        },
    )
}

@Composable
internal fun QuestionDraftDialog(
    session: StudySession,
    inbox: CommunityDraftInbox?,
    id: String,
    prompt: String,
    close: () -> Unit,
) {
    if (inbox == null) {
        PracticeError(ErrorCode.UNAUTHENTICATED, close)
        return
    }
    val scope = rememberCoroutineScope()
    var body by rememberSaveable(id) { mutableStateOf("") }
    var loaded by rememberSaveable(id) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<ErrorCode?>(null) }
    LaunchedEffect(id) {
        if (!loaded) {
            try {
                body = inbox.get(session, id)?.body ?: prompt
                loaded = true
            } catch (failure: StudyDataException) {
                error = failure.code
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!saving) close() },
        title = { Text(stringResource(R.string.practice_private)) },
        text = {
            if (saved) Text(stringResource(R.string.practice_saved))
            else OutlinedTextField(body, { body = it; error = null }, enabled = loaded && !saving,
                label = { Text(stringResource(R.string.practice_body)) },
                supportingText = { error?.let { StudyError(it) } },
            )
        },
        dismissButton = { if (!saving && !saved) Close(close) },
        confirmButton = {
            if (saved) Close(close)
            else TextButton(enabled = loaded && !saving && body.isNotBlank(), onClick = {
                saving = true
                scope.launch {
                    try {
                        inbox.submit(session, CommunityDraft(id, CommunityDraft.Origin.WRONG_ANSWER,
                            CommunityDraft.PostType.QUESTION, body.trim(), System.currentTimeMillis()))
                        saved = true
                    } catch (failure: StudyDataException) {
                        error = failure.code
                    } finally {
                        saving = false
                    }
                }
            }) { Text(stringResource(R.string.practice_save_draft)) }
        },
    )
}
