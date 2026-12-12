package com.example.dailylearn.feature.assessment

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.dailylearn.R
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.FeatureScreen

@Composable
internal fun QuestionBankScreen(
    owner: StudySession,
    repository: QuestionBankRepository,
    onBack: () -> Unit,
    localStorage: Boolean,
) {
    val model = viewModel(key = assessmentScopeKey(owner)) { QuestionBankViewModel(repository) }
    val state by model.state.collectAsStateWithLifecycle()
    val draft = state.draft
    BackHandler(enabled = draft != null, onBack = model::closeEditor)
    val title = when {
        draft == null -> R.string.assessment_bank
        state.editing == null -> R.string.assessment_add_question
        else -> R.string.assessment_edit_question
    }
    FeatureScreen(stringResource(title), if (draft == null) onBack else model::closeEditor) {
        if (localStorage) Text(stringResource(R.string.assessment_local_storage))
        state.error?.let { error ->
            val message = when (error) {
                QuestionBankError.LOAD -> R.string.assessment_bank_load_error
                QuestionBankError.SAVE -> R.string.assessment_bank_save_error
                QuestionBankError.INVALID -> R.string.assessment_bank_invalid
                QuestionBankError.VERSION_CONFLICT -> R.string.assessment_bank_version_conflict
            }
            Text(stringResource(message), color = MaterialTheme.colorScheme.error)
            if (error == QuestionBankError.LOAD) {
                TextButton(onClick = model::load) { Text(stringResource(R.string.assessment_retry)) }
            }
            if (error == QuestionBankError.VERSION_CONFLICT) {
                TextButton(onClick = model::closeEditor) { Text(stringResource(R.string.assessment_bank_reload)) }
            }
        }
        if (state.busy) CircularProgressIndicator()
        if (draft == null) {
            if (state.error == QuestionBankError.LOAD || state.busy) return@FeatureScreen
            Button(onClick = { model.edit() }) { Text(stringResource(R.string.assessment_add_question)) }
            if (state.questions.isEmpty()) Text(stringResource(R.string.assessment_bank_empty))
            state.questions.forEach { question ->
                TextButton(onClick = { model.edit(question) }) {
                    Text(question.draft.text, style = MaterialTheme.typography.titleMedium)
                }
                Text(question.draft.topic)
            }
        } else {
            OutlinedTextField(
                value = draft.text, onValueChange = { value -> model.change { it.copy(text = value) } },
                label = { Text(stringResource(R.string.exercise_question)) },
                enabled = !state.busy, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.topic, onValueChange = { value -> model.change { it.copy(topic = value) } },
                label = { Text(stringResource(R.string.assessment_topic)) },
                enabled = !state.busy, modifier = Modifier.fillMaxWidth(),
            )
            draft.options.forEachIndexed { index, option ->
                OutlinedTextField(
                    value = option,
                    onValueChange = { value ->
                        model.change { it.copy(options = it.options.mapIndexed { i, text -> if (i == index) value else text }) }
                    },
                    label = { Text(stringResource(R.string.assessment_option, index + 1)) },
                    enabled = !state.busy, modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(stringResource(R.string.assessment_correct_option))
            draft.options.forEachIndexed { index, _ ->
                val label = if (draft.correctOption == index) R.string.assessment_correct_selected
                else R.string.assessment_mark_correct
                TextButton(
                    enabled = !state.busy, onClick = { model.change { it.copy(correctOption = index) } },
                ) { Text(stringResource(label, index + 1)) }
            }
            Button(
                enabled = !state.busy && state.error != QuestionBankError.VERSION_CONFLICT,
                onClick = model::save,
            ) { Text(stringResource(R.string.assessment_save)) }
        }
    }
}
