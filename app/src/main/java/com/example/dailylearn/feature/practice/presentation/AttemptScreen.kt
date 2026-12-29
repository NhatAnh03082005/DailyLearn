package com.example.dailylearn.feature.practice.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.FeatureTopBar
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudySection
import com.example.dailylearn.feature.practice.domain.Attempt
import com.example.dailylearn.feature.practice.domain.AttemptStore
import com.example.dailylearn.feature.practice.domain.Exam
import com.example.dailylearn.feature.practice.domain.ExamQuestion
import java.text.DateFormat
import java.util.Date

@Composable
internal fun AttemptScreen(
    session: StudySession,
    store: AttemptStore,
    exam: Exam?,
    onCard: (String, String) -> Unit,
    onDraft: (ExamQuestion) -> Unit,
    onAsk: (String, ExamQuestion) -> Unit,
    onBack: () -> Unit,
    onCitation: (Citation) -> Unit = {},
) {
    val model = viewModel<AttemptViewModel>(key = "attempt/${session.userId}/${session.workspaceId}/${exam?.id}") {
        AttemptViewModel(session, store)
    }
    val state by model.state.collectAsStateWithLifecycle()
    val active = state.active
    var notebook by rememberSaveable { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    val leave: (Boolean) -> Unit = { force ->
        when {
            active != null && (exam == null || notebook) -> model.leave(force) { model.load() }
            notebook -> notebook = false
            else -> model.leave(force, onBack)
        }
    }
    val back: () -> Unit = {
        if (active != null && state.failed) discard = true else leave(false)
    }
    BackHandler(onBack = back)
    if (discard) AlertDialog(
        onDismissRequest = { discard = false },
        title = { Text(stringResource(R.string.attempt_discard)) },
        confirmButton = {
            TextButton({ discard = false; leave(true) }) { Text(stringResource(R.string.back)) }
        },
        dismissButton = {
            Button({ discard = false; model.retry() }) { Text(stringResource(R.string.attempt_retry)) }
        },
    )
    LaunchedEffect(model) {
        if (exam == null && active == null) model.load()
    }
    val title = active?.exam?.title ?: exam?.title ?: stringResource(R.string.attempt_history)
    when {
        active == null && !notebook && exam != null -> FeatureScreen(title, back) {
            if (exam.ai) Text(stringResource(R.string.attempt_ai))
            StudySection(stringResource(R.string.attempt_duration))
            var minutes by rememberSaveable { mutableStateOf(0) }
            listOf(0, 5, 15, 30, 60).forEach { n ->
                FilterChip(minutes == n, { minutes = n }, {
                    Text(if (n == 0) stringResource(R.string.attempt_unlimited) else stringResource(R.string.attempt_minutes, n))
                })
            }
            Button({ model.start(exam, minutes) }) { Text(stringResource(R.string.attempt_start)) }
        }
        active != null && !active.submitted -> {
            LifecycleResumeEffect(active.id) {
                model.resume()
                onPauseOrDispose { model.pause() }
            }
            key(active.index) {
                FeatureScreen(title, back) {
                    if (state.failed) SaveFailure(model::retry)
                    QuestionPanel(active, { update ->
                        model.change { current ->
                            if (current.id == active.id && current.index == active.index) update(current) else current
                        }
                    }, model::submit)
                }
            }
        }
        active?.submitted == true && (state.failed || state.saving) -> FeatureScreen(title, back) {
            if (state.failed) SaveFailure(model::retry) else Text(stringResource(R.string.attempt_saving))
        }
        else -> Scaffold(topBar = { FeatureTopBar(if (notebook && active == null) {
            stringResource(R.string.attempt_notebook)
        } else title, back) }) { padding ->
            val history = state.history
            key(notebook, active?.id) {
                LazyColumn(
                    Modifier.padding(padding).fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when {
                        active != null -> {
                            item {
                                StudyPanel(Modifier.widthIn(max = 720.dp)) {
                                    if (active.remainingMillis == 0L) Text(stringResource(R.string.attempt_timeout))
                                    if (active.exam.ai) Text(stringResource(R.string.attempt_ai))
                                    StudySection(stringResource(R.string.attempt_grade, active.percent))
                                    Text(stringResource(R.string.attempt_counts, active.correct, active.wrong.size, active.blank))
                                    if (active.mistakes.isNotEmpty()) {
                                        Button({
                                            notebook = true
                                            model.load()
                                        }) { Text(stringResource(R.string.attempt_notebook)) }
                                    }
                                }
                            }
                            items(active.exam.questions) { q ->
                                ReviewPanel(active, q, onCard, onDraft, onAsk, onCitation)
                            }
                        }
                        state.failed -> item {
                            StudyError(ErrorCode.UNAVAILABLE)
                            Button(model::retry) { Text(stringResource(R.string.attempt_retry)) }
                        }
                        history == null -> item { CircularProgressIndicator() }
                        notebook -> {
                            if (history.none { it.mistakes.isNotEmpty() }) {
                                item { Text(stringResource(R.string.attempt_empty_errors)) }
                            }
                            history.forEach { result ->
                                items(result.mistakes) { q ->
                                    ReviewPanel(result, q, onCard, onDraft, onAsk, onCitation) {
                                        model.start(result.retryExam(q), 0)
                                    }
                                }
                            }
                        }
                        else -> {
                            item {
                                OutlinedButton({ notebook = true }) { Text(stringResource(R.string.attempt_notebook)) }
                            }
                            if (history.isEmpty()) item { Text(stringResource(R.string.attempt_empty)) }
                            items(history, key = { it.id }) { entry ->
                                StudyPanel(Modifier.widthIn(max = 720.dp)) {
                                    StudySection(entry.exam.title)
                                    if (entry.exam.ai) Text(stringResource(R.string.attempt_ai))
                                    Text(DateFormat.getDateTimeInstance().format(Date(entry.submittedAtMillis ?: entry.startedAtMillis)))
                                    if (entry.submitted) Text(stringResource(R.string.attempt_grade, entry.percent))
                                    Button({ model.open(entry) }) {
                                        Text(stringResource(if (entry.submitted) R.string.attempt_review else R.string.attempt_continue))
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

@Composable
private fun SaveFailure(retry: () -> Unit) {
    Text(stringResource(R.string.attempt_failed), color = MaterialTheme.colorScheme.error)
    Button(retry) { Text(stringResource(R.string.attempt_retry)) }
}

@Composable
private fun QuestionPanel(a: Attempt, change: ((Attempt) -> Attempt) -> Unit, submit: () -> Unit) {
    val q = a.current
    val count = a.exam.questions.size
    if (a.exam.ai) Text(stringResource(R.string.attempt_ai))
    a.remainingMillis?.let {
        val seconds = (it + 999) / 1_000
        Text(stringResource(R.string.attempt_clock, seconds / 60, seconds % 60), style = MaterialTheme.typography.titleLarge)
    }
    LinearProgressIndicator(progress = { a.answers.size.toFloat() / count }, modifier = Modifier.fillMaxWidth())
    StudySection(stringResource(R.string.attempt_progress, a.index + 1, count))
    StudyPanel {
        Text(q.prompt, style = MaterialTheme.typography.titleMedium)
        Column(Modifier.selectableGroup()) {
            q.options.forEach { option ->
                val selected = a.answers[q.id] == option.id
                Row(
                    Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) {
                        change { it.answer(option.id) }
                    }.padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected, null)
                    Text(option.text)
                }
            }
        }
        if (q.id in a.answers) {
            TextButton({ change { it.answer(null) } }) { Text(stringResource(R.string.attempt_clear)) }
        }
    }
    val flagged = q.id in a.flags
    Row(
        Modifier.fillMaxWidth().toggleable(flagged, role = Role.Checkbox) { change(Attempt::toggleFlag) }
            .padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(flagged, null)
        Text(stringResource(R.string.attempt_flag))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton({ change { it.copy(index = it.index - 1) } }, enabled = a.index > 0) {
            Text(stringResource(R.string.attempt_previous))
        }
        Button({ change { it.copy(index = it.index + 1) } }, enabled = a.index < count - 1) {
            Text(stringResource(R.string.attempt_next))
        }
    }
    if (a.flags.isNotEmpty()) {
        Text(stringResource(R.string.attempt_jump))
        a.exam.questions.forEachIndexed { i, question ->
            if (question.id in a.flags) {
                TextButton({ change { it.copy(index = i) } }) {
                    Text(stringResource(R.string.attempt_progress, i + 1, count))
                }
            }
        }
    }
    var confirm by rememberSaveable { mutableStateOf(false) }
    Button({ confirm = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.attempt_submit)) }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.attempt_submit)) },
        text = { Text(stringResource(R.string.attempt_summary, a.blank, a.flags.size)) },
        confirmButton = { Button(submit) { Text(stringResource(R.string.attempt_submit)) } },
        dismissButton = {
            TextButton({ confirm = false }) { Text(stringResource(R.string.attempt_continue_exam)) }
        },
    )
}

@Composable
private fun ReviewPanel(
    attempt: Attempt,
    question: ExamQuestion,
    onCard: (String, String) -> Unit,
    onDraft: (ExamQuestion) -> Unit,
    onAsk: (String, ExamQuestion) -> Unit,
    onCitation: (Citation) -> Unit,
    retry: (() -> Unit)? = null,
) {
    val chosen = attempt.answers[question.id]
    val wrong = chosen != null && chosen != question.correctOptionId
    StudyPanel(Modifier.widthIn(max = 720.dp)) {
        if (retry != null) {
            StudySection(attempt.exam.title)
            if (attempt.exam.ai) Text(stringResource(R.string.attempt_ai))
        }
        Text(question.prompt, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(when {
            chosen == null -> R.string.attempt_blank
            wrong -> R.string.attempt_wrong
            else -> R.string.attempt_right
        }))
        question.options.forEach { option ->
            Text(when (option.id) {
                question.correctOptionId -> stringResource(R.string.attempt_correct, option.text)
                chosen -> stringResource(R.string.attempt_chosen, option.text)
                else -> option.text
            })
        }
        if (question.explanation.isNotBlank()) Text(question.explanation)
        question.citations.forEach { CitationLink(it, onCitation) }
        val deck = attempt.exam.deckId
        val card = question.cardId
        if (wrong && deck != null && card != null) {
            Button({ onCard(deck, card) }) { Text(stringResource(R.string.attempt_card)) }
        }
        if (retry != null) {
            Button(retry) { Text(stringResource(R.string.attempt_redo)) }
            OutlinedButton({ onDraft(question) }) { Text(stringResource(R.string.attempt_draft)) }
            OutlinedButton({
                val index = attempt.exam.questions.indexOf(question)
                onAsk("mistake-${attempt.id}-$index", question)
            }) { Text(stringResource(R.string.attempt_ask)) }
        }
    }
}
