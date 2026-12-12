package com.example.dailylearn.feature.knowledge

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal enum class SummaryMaterialKind(val label: Int) {
    FLASHCARD(R.string.summary_material_flashcard),
    SHORT_ANSWER(R.string.summary_material_question),
}

internal fun encodeSummaryMaterial(
    kind: SummaryMaterialKind,
    question: String,
    answer: String,
    segment: SummarySegment,
): String {
    require(question.isNotBlank() && answer.isNotBlank() && segment.citations.isNotEmpty())
    return JSONObject()
        .put("schemaVersion", 1)
        .put("kind", kind.name)
        .put("question", question.trim())
        .put("answer", answer.trim())
        .put("citations", encodeCitations(segment.citations))
        .toString(2)
}

@Composable
internal fun SummaryMaterialDraftDialog(
    segment: SummarySegment,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(SummaryMaterialKind.FLASHCARD) }
    var question by rememberSaveable { mutableStateOf("") }
    var answer by rememberSaveable { mutableStateOf(segment.text) }
    var pickingFile by rememberSaveable { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var failed by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val resolver = LocalContext.current.contentResolver
    val busy = pickingFile || writing
    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        pickingFile = false
        if (uri != null) {
            writing = true
            val payload = encodeSummaryMaterial(kind, question, answer, segment)
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val output = checkNotNull(resolver.openOutputStream(uri))
                        output.bufferedWriter(Charsets.UTF_8).use { it.write(payload) }
                    }
                    onSaved()
                } catch (canceled: CancellationException) {
                    throw canceled
                } catch (_: Exception) {
                    failed = true
                } finally {
                    writing = false
                }
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.summary_create_material)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SummaryMaterialKind.entries.forEach { option ->
                        FilterChip(
                            selected = option == kind,
                            enabled = !busy,
                            onClick = { kind = option },
                            label = { Text(stringResource(option.label)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text(stringResource(R.string.summary_material_prompt)) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = answer,
                    onValueChange = { answer = it },
                    label = { Text(stringResource(R.string.summary_material_answer)) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.summary_material_citations, segment.citations.size))
                if (failed) {
                    Text(stringResource(R.string.summary_material_failed), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && question.isNotBlank() && answer.isNotBlank(),
                onClick = {
                    failed = false
                    pickingFile = true
                    try {
                        createFile.launch("DailyLearn-study-material.json")
                    } catch (_: ActivityNotFoundException) {
                        pickingFile = false
                        failed = true
                    }
                },
            ) { Text(stringResource(R.string.summary_material_export)) }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
