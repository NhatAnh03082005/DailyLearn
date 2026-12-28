package com.example.dailylearn.feature.assessment.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.feature.assessment.domain.CreateSolutionDraft
import com.example.dailylearn.feature.assessment.domain.SolutionDraft

@Composable
internal fun SolutionDraftAction(question: String, solution: String) {
    var visible by remember(solution) { mutableStateOf(false) }
    TextButton(onClick = { visible = true }) { Text(stringResource(R.string.assessment_draft_open)) }
    if (!visible) return

    var selection by remember(solution) { mutableStateOf(TextFieldValue(solution)) }
    var draft by remember(solution) { mutableStateOf<SolutionDraft?>(null) }
    var invalid by remember { mutableStateOf(false) }
    fun preview(community: Boolean) {
        val indexes = selection.selection.min until selection.selection.max
        draft = if (community) CreateSolutionDraft.community(solution, indexes)
        else CreateSolutionDraft.flashcard(question, solution, indexes)
        invalid = draft == null
    }

    AlertDialog(
        onDismissRequest = { visible = false },
        title = { Text(stringResource(R.string.assessment_draft_open)) },
        text = {
            Column(Modifier.heightIn(max = 350.dp).verticalScroll(rememberScrollState())) {
                when (val content = draft) {
                    null -> {
                        OutlinedTextField(value = selection, onValueChange = { selection = it }, readOnly = true,
                            modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.assessment_draft_select)) })
                        if (invalid) Text(stringResource(R.string.assessment_draft_invalid), color = MaterialTheme.colorScheme.error)
                    }
                    is SolutionDraft.Flashcard -> SelectionContainer {
                        Column {
                            Text(content.question, style = MaterialTheme.typography.titleSmall)
                            Text(content.answer)
                            Text(stringResource(R.string.assessment_draft_practice_pending))
                        }
                    }
                    is SolutionDraft.Community -> SelectionContainer {
                        Column {
                            Text(content.body)
                            Text(stringResource(R.string.assessment_draft_community_pending))
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (draft == null) {
                TextButton(enabled = !selection.selection.collapsed, onClick = { preview(false) }) {
                    Text(stringResource(R.string.assessment_draft_flashcard))
                }
                TextButton(enabled = !selection.selection.collapsed, onClick = { preview(true) }) {
                    Text(stringResource(R.string.assessment_draft_community))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (draft == null) visible = false else draft = null }) {
                Text(stringResource(R.string.reader_note_close))
            }
        },
    )
}
