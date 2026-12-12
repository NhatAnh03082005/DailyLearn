package com.example.dailylearn.feature.planner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudyPlannerScreen(model: StudyPlannerViewModel, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) {
        DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }

    FeatureScreen(stringResource(R.string.planner_title), onBack) {
        OutlinedTextField(
            value = state.title,
            onValueChange = model::setTitle,
            label = { Text(stringResource(R.string.planner_task_title)) },
            enabled = state.canWrite,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                enabled = state.canWrite,
                onClick = {
                    focus.clearFocus()
                    showDatePicker = true
                },
            ) {
                Text(state.dateUtcMillis?.let { dateFormat.format(Date(it)) }
                    ?: stringResource(R.string.planner_choose_date))
            }
            Button(
                enabled = state.canAdd,
                onClick = {
                    focus.clearFocus()
                    model.addTask()
                },
            ) {
                Text(stringResource(R.string.planner_add_task))
            }
        }

        if (state.loading || state.saving) CircularProgressIndicator()
        if (state.loadFailed) {
            Text(stringResource(R.string.planner_load_failed), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = model::load) { Text(stringResource(R.string.planner_retry)) }
        }
        if (state.saveFailed) {
            Text(stringResource(R.string.planner_save_failed), color = MaterialTheme.colorScheme.error)
        }
        if (state.tasks.isEmpty() && !state.loading && !state.loadFailed) {
            Text(stringResource(R.string.planner_empty))
        }
        state.tasks.forEach { task ->
            StudyTaskCard(task, dateFormat.format(Date(task.scheduledDateUtcMillis)), state.canWrite) {
                model.completeTask(task.id)
            }
        }
    }

    if (showDatePicker) {
        val picker = rememberDatePickerState(initialSelectedDateMillis = state.dateUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    enabled = picker.selectedDateMillis != null,
                    onClick = {
                        picker.selectedDateMillis?.let(model::setDate)
                        showDatePicker = false
                    },
                ) { Text(stringResource(R.string.planner_confirm_date)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        ) { DatePicker(state = picker) }
    }
}

@Composable
private fun StudyTaskCard(task: StudyTask, date: String, enabled: Boolean, onComplete: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(task.title, style = MaterialTheme.typography.titleMedium)
            Text(date)
            if (task.completed) {
                Text(stringResource(R.string.planner_completed), color = MaterialTheme.colorScheme.primary)
            } else {
                val action = stringResource(R.string.planner_complete_task_description, task.title)
                TextButton(
                    enabled = enabled,
                    onClick = onComplete,
                    modifier = Modifier.semantics { contentDescription = action },
                ) { Text(stringResource(R.string.planner_complete_task)) }
            }
        }
    }
}
