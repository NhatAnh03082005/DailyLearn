package com.example.dailylearn.feature.planner

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudyPlannerScreen(model: StudyPlannerViewModel, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val context = LocalContext.current
    var permissionTaskId by rememberSaveable { mutableStateOf<Long?>(null) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            permissionTaskId?.let { model.setReminder(it, true) }
            permissionDenied = false
        } else {
            permissionDenied = true
        }
        permissionTaskId = null
    }
    val locale = LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale) {
        DateFormat.getDateInstance(DateFormat.MEDIUM, locale).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var pickerTarget by rememberSaveable { mutableStateOf("schedule") }
    var rescheduleTaskId by rememberSaveable { mutableStateOf<Long?>(null) }
    var period by rememberSaveable { mutableStateOf(PlannerPeriod.ALL) }
    var calendarAnchor by rememberSaveable { mutableStateOf(PlannerCalendar.today()) }
    val range = remember(calendarAnchor, period, locale) {
        if (period == PlannerPeriod.ALL) null else PlannerCalendar.range(calendarAnchor, period, locale)
    }
    val visibleTasks = if (range == null) state.tasks else state.tasks.filter {
        it.scheduledDateUtcMillis >= range.start && it.scheduledDateUtcMillis < range.endExclusive
    }

    FeatureScreen(stringResource(R.string.planner_title), onBack) {
        Text(stringResource(R.string.planner_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    pickerTarget = "schedule"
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
        Text(stringResource(R.string.planner_priority))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                0 to R.string.planner_priority_low,
                1 to R.string.planner_priority_normal,
                2 to R.string.planner_priority_high,
            ).forEach { (priority, label) ->
                FilterChip(
                    selected = state.priority == priority,
                    onClick = { model.setPriority(priority) },
                    enabled = state.canWrite,
                    label = { Text(stringResource(label)) },
                )
            }
        }
        OutlinedTextField(
            value = state.duration,
            onValueChange = model::setDuration,
            label = { Text(stringResource(R.string.planner_duration)) },
            enabled = state.canWrite,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            isError = state.duration.toIntOrNull()?.let { it in 1..1440 } != true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            enabled = state.canWrite,
            onClick = {
                focus.clearFocus()
                pickerTarget = "deadline"
                showDatePicker = true
            },
        ) {
            Text(state.deadlineUtcMillis?.let {
                stringResource(R.string.planner_deadline_value, dateFormat.format(Date(it)))
            } ?: stringResource(R.string.planner_choose_deadline))
        }
        if (state.deadlineUtcMillis != null) {
            TextButton(onClick = { model.setDeadline(null) }, enabled = state.canWrite) {
                Text(stringResource(R.string.planner_clear_deadline))
            }
        }
        if (state.deadlineUtcMillis != null && state.dateUtcMillis != null &&
            state.dateUtcMillis!! > state.deadlineUtcMillis!!
        ) {
            Text(stringResource(R.string.planner_date_after_deadline), color = MaterialTheme.colorScheme.error)
        }

        if (state.loading || state.saving) CircularProgressIndicator()
        if (state.loadFailed) {
            Text(stringResource(R.string.planner_load_failed), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = model::load) { Text(stringResource(R.string.planner_retry)) }
        }
        if (state.saveFailed) {
            Text(stringResource(R.string.planner_save_failed), color = MaterialTheme.colorScheme.error)
        }
        if (permissionDenied) {
            Text(stringResource(R.string.reminder_permission_denied), color = MaterialTheme.colorScheme.error)
        }
        Text(stringResource(R.string.planner_view), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                PlannerPeriod.ALL to R.string.planner_all,
                PlannerPeriod.WEEK to R.string.planner_week,
                PlannerPeriod.MONTH to R.string.planner_month,
            ).forEach { (value, label) ->
                FilterChip(selected = period == value, onClick = { period = value },
                    label = { Text(stringResource(label)) })
            }
        }
        if (range != null) {
            val periodLabel = if (period == PlannerPeriod.WEEK) {
                stringResource(
                    R.string.planner_week_range,
                    dateFormat.format(Date(range.start)),
                    dateFormat.format(Date(range.endExclusive - 1)),
                )
            } else {
                remember(locale) {
                    SimpleDateFormat("LLLL yyyy", locale).apply { timeZone = TimeZone.getTimeZone("UTC") }
                }.format(Date(range.start))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { calendarAnchor = PlannerCalendar.move(calendarAnchor, period, -1, locale) }) {
                    Text(stringResource(R.string.planner_previous))
                }
                OutlinedButton(onClick = { calendarAnchor = PlannerCalendar.today() }) {
                    Text(stringResource(R.string.planner_today))
                }
                OutlinedButton(onClick = { calendarAnchor = PlannerCalendar.move(calendarAnchor, period, 1, locale) }) {
                    Text(stringResource(R.string.planner_next))
                }
            }
            Text(periodLabel, style = MaterialTheme.typography.titleMedium)
        }
        if (visibleTasks.isEmpty() && !state.loading && !state.loadFailed) {
            Text(stringResource(if (state.tasks.isEmpty()) R.string.planner_empty else R.string.planner_period_empty))
        }
        visibleTasks.forEach { task ->
            StudyTaskCard(
                task = task,
                date = dateFormat.format(Date(task.scheduledDateUtcMillis)),
                deadline = task.deadlineUtcMillis?.let { dateFormat.format(Date(it)) },
                enabled = state.canWrite,
                onComplete = { model.completeTask(task.id) },
                onReschedule = {
                    rescheduleTaskId = task.id
                    pickerTarget = "reschedule"
                    showDatePicker = true
                },
                onReminder = {
                    if (task.reminderEnabled) {
                        model.setReminder(task.id, false)
                    } else if (Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permissionTaskId = task.id
                        permissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        permissionDenied = false
                        model.setReminder(task.id, true)
                    }
                },
            )
        }
    }

    if (showDatePicker) {
        val initialDate = when (pickerTarget) {
            "deadline" -> state.deadlineUtcMillis
            "reschedule" -> state.tasks.firstOrNull { it.id == rescheduleTaskId }?.scheduledDateUtcMillis
            else -> state.dateUtcMillis
        }
        val picker = rememberDatePickerState(initialSelectedDateMillis = initialDate)
        val deadline = state.tasks.firstOrNull { it.id == rescheduleTaskId }?.deadlineUtcMillis
        val tooLate = pickerTarget == "reschedule" && deadline != null &&
            picker.selectedDateMillis?.let { it > deadline } == true
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    enabled = picker.selectedDateMillis != null && !tooLate,
                    onClick = {
                        picker.selectedDateMillis?.let { date ->
                            when (pickerTarget) {
                                "deadline" -> model.setDeadline(date)
                                "reschedule" -> {
                                    rescheduleTaskId?.let { model.rescheduleTask(it, date) }
                                    calendarAnchor = date
                                }
                                else -> {
                                    model.setDate(date)
                                    calendarAnchor = date
                                }
                            }
                        }
                        showDatePicker = false
                    },
                ) { Text(stringResource(R.string.planner_confirm_date)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        ) {
            Column {
                DatePicker(state = picker)
                if (tooLate) {
                    Text(
                        stringResource(R.string.planner_date_after_deadline),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StudyTaskCard(
    task: StudyTask,
    date: String,
    deadline: String?,
    enabled: Boolean,
    onComplete: () -> Unit,
    onReschedule: () -> Unit,
    onReminder: () -> Unit,
) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(task.title, style = MaterialTheme.typography.titleMedium)
            Text(date)
            val priority = when (task.priority) {
                0 -> R.string.planner_priority_low
                2 -> R.string.planner_priority_high
                else -> R.string.planner_priority_normal
            }
            Text(stringResource(R.string.planner_task_details, stringResource(priority), task.durationMinutes))
            if (deadline != null) Text(stringResource(R.string.planner_deadline_value, deadline))
            if (task.completed) {
                Text(stringResource(R.string.planner_completed), color = MaterialTheme.colorScheme.primary)
            } else {
                val action = stringResource(R.string.planner_complete_task_description, task.title)
                TextButton(
                    enabled = enabled,
                    onClick = onComplete,
                    modifier = Modifier.semantics { contentDescription = action },
                ) { Text(stringResource(R.string.planner_complete_task)) }
                val reschedule = stringResource(R.string.planner_reschedule_description, task.title)
                TextButton(
                    enabled = enabled,
                    onClick = onReschedule,
                    modifier = Modifier.semantics { contentDescription = reschedule },
                ) { Text(stringResource(R.string.planner_reschedule)) }
                TextButton(
                    enabled = enabled && (task.reminderEnabled || task.scheduledDateUtcMillis >= PlannerCalendar.today()),
                    onClick = onReminder,
                ) {
                    Text(stringResource(if (task.reminderEnabled) R.string.reminder_disable else R.string.reminder_enable))
                }
            }
        }
    }
}
