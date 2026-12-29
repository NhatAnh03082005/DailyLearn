package com.example.dailylearn.feature.journey.presentation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudySection
import com.example.dailylearn.core.ui.StudyIcon
import com.example.dailylearn.core.ui.StudyGlyph
import com.example.dailylearn.feature.journey.domain.StudyCalendar
import java.text.DateFormat
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@Composable
internal fun StudyCalendarScreen(model: StudyCalendarViewModel, onBack: () -> Unit, onDay: (String) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, model) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) model.refreshToday() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val locale = LocalConfiguration.current.locales[0]
    FeatureScreen(stringResource(R.string.journey_calendar_title), onBack) {
        StudySection(stringResource(R.string.journey_calendar_heading), stringResource(R.string.journey_calendar_subtitle))
        when {
            state.loading -> LoadingPanel()
            state.failed -> ErrorPanel(model::retry)
            else -> {
                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StudyIcon(StudyGlyph.SPARK, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(stringResource(if (state.status.learnedToday) R.string.journey_today_lit else R.string.journey_today_unlit),
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(pluralStringResource(R.plurals.journey_streak, state.status.currentStreak, state.status.currentStreak),
                                style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(pluralStringResource(R.plurals.journey_total, state.status.totalStudyDays, state.status.totalStudyDays),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
                StudyPanel {
                    val previousLabel = stringResource(R.string.journey_previous_month)
                    val nextLabel = stringResource(R.string.journey_next_month)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { model.move(-1) }, modifier = Modifier.semantics {
                            contentDescription = previousLabel }) { Text("‹", style = MaterialTheme.typography.headlineMedium) }
                        Text(monthLabel(state.month.year, state.month.month, locale),
                            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        TextButton(onClick = { model.move(1) }, modifier = Modifier.semantics {
                            contentDescription = nextLabel }) { Text("›", style = MaterialTheme.typography.headlineMedium) }
                    }
                    CalendarGrid(state, locale) { date -> model.select(date); onDay(date) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.journey_calendar_legend), color = MaterialTheme.colorScheme.tertiary,
                            style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = model::goToday) { Text(stringResource(R.string.journey_go_today)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarGrid(state: CalendarUiState, locale: Locale, onDay: (String) -> Unit) {
    val grid = StudyCalendar.grid(state.month, locale)
    val symbols = DateFormatSymbols.getInstance(locale).shortWeekdays
    val studied = state.dates.toSet()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth()) {
            repeat(7) { index ->
                val weekday = (grid.firstDayOfWeek - 1 + index) % 7 + 1
                val label = if (locale.language == "vi") {
                    listOf("", "CN", "T2", "T3", "T4", "T5", "T6", "T7")[weekday]
                } else symbols[weekday]
                val fullWeekday = DateFormatSymbols.getInstance(locale).weekdays[weekday]
                Text(label, Modifier.weight(1f).semantics { contentDescription = fullWeekday }, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        val cells = List(grid.leadingEmptyDays) { null } + (1..grid.daysInMonth).map { it }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { index ->
                    val day = week.getOrNull(index)
                    if (day == null) Box(Modifier.weight(1f).heightIn(min = 48.dp))
                    else {
                        val date = state.month.date(day)
                        val isToday = date == state.today
                        val isSelected = date == state.selectedDate
                        val hasStudy = date in studied
                        val fullDate = fullDateLabel(date, locale)
                        val todayLabel = if (isToday) stringResource(R.string.journey_day_today, fullDate) else fullDate
                        val selectedLabel = if (isSelected) stringResource(R.string.journey_day_selected, todayLabel) else todayLabel
                        val description = stringResource(if (hasStudy) R.string.journey_day_studied else R.string.journey_day_not_studied, selectedLabel)
                        Surface(onClick = { onDay(date) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .semantics { contentDescription = description },
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = if (isToday || isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(day.toString(), style = MaterialTheme.typography.bodyMedium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                                if (hasStudy) Surface(Modifier.padding(top = 2.dp).size(5.dp), shape = CircleShape,
                                    color = MaterialTheme.colorScheme.tertiary) {}
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudyDayDetailScreen(model: StudyCalendarViewModel, date: String, onBack: () -> Unit, onPractice: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    LaunchedEffect(date) { model.select(date) }
    FeatureScreen(stringResource(R.string.journey_detail_title), onBack) {
        StudySection(stringResource(R.string.journey_detail_title), fullDateLabel(date, locale))
        when {
            state.loading || state.selectedDate != date -> LoadingPanel()
            state.failed -> ErrorPanel(model::retry)
            state.activities.isEmpty() -> StudyPanel {
                Text(stringResource(R.string.journey_empty_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.journey_empty_message), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = onPractice) { Text(stringResource(R.string.journey_start_studying)) }
            }
            else -> state.activities.forEach { activity ->
                StudyPanel {
                    Text(stringResource(when (activity.activityType) {
                        "FLASHCARD_REVIEW" -> R.string.journey_review
                        "QUIZ_SUBMISSION" -> R.string.journey_quiz
                        "EXAM_SUBMISSION" -> R.string.journey_exam
                        else -> R.string.journey_activity_unknown
                    }), style = MaterialTheme.typography.titleMedium)
                    Text(activity.topic, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable private fun LoadingPanel() {
    val label = stringResource(R.string.journey_loading)
    CircularProgressIndicator(Modifier.semantics { contentDescription = label })
}
@Composable private fun ErrorPanel(retry: () -> Unit) {
    StudyPanel {
        Text(stringResource(R.string.journey_error), color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = retry) { Text(stringResource(R.string.journey_retry)) }
    }
}

private fun monthLabel(year: Int, month: Int, locale: Locale): String =
    SimpleDateFormat("MMMM yyyy", locale).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(year, month - 1, 1, 12, 0) }.time)

private fun fullDateLabel(date: String, locale: Locale): String {
    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
    val parsed = parser.parse(date) ?: return date
    return DateFormat.getDateInstance(DateFormat.FULL, locale).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(parsed)
}
