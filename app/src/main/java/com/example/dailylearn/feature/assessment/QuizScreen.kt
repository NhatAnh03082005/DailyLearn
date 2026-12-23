package com.example.dailylearn.feature.assessment

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.dailylearn.R
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.FeatureScreen

@Composable
internal fun QuizScreen(
    owner: StudySession,
    bank: QuestionBankRepository,
    repository: QuizRepository,
    sampleQuestions: List<Question>,
    onBack: () -> Unit,
    eventSink: LearningEventSink? = null,
    onQualifiedStudy: (suspend (Long) -> Unit)? = null,
) {
    val model = viewModel(key = assessmentScopeKey(owner)) {
        QuizViewModel(
            bank = bank,
            repository = repository,
            owner = owner,
            sampleQuestions = sampleQuestions,
            onQualifiedStudy = onQualifiedStudy,
            eventSink = eventSink,
        )
    }
    val state by model.state.collectAsStateWithLifecycle()
    FeatureScreen(stringResource(R.string.assessment_quiz), onBack) {
        state.error?.let { error ->
            val message = when (error) {
                QuizError.LOAD -> R.string.assessment_quiz_load_error
                QuizError.SUBMIT -> R.string.assessment_quiz_submit_error
                QuizError.EVENT -> R.string.assessment_quiz_event_error
            }
            Text(stringResource(message), color = MaterialTheme.colorScheme.error)
            if (error == QuizError.LOAD) {
                TextButton(onClick = model::load) { Text(stringResource(R.string.assessment_retry)) }
            }
        }
        if (state.loading || state.submitting) CircularProgressIndicator()
        val draft = state.draft
        if (draft != null) {
            val question = draft.questions[state.currentIndex]
            if (draft.sample) Text(stringResource(R.string.assessment_sample_questions))
            Text(stringResource(R.string.assessment_quiz_position, state.currentIndex + 1, draft.questions.size))
            Text(question.draft.text, style = MaterialTheme.typography.titleLarge)
            Column(Modifier.selectableGroup()) {
                question.draft.options.forEachIndexed { index, option ->
                    val selected = draft.answers[state.currentIndex] == index
                    Row(
                        modifier = Modifier.fillMaxWidth().selectable(
                            selected = selected, onClick = { model.choose(index) },
                            enabled = !state.submitting, role = Role.RadioButton,
                        ).padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null, enabled = !state.submitting)
                        Text(option, Modifier.padding(start = 12.dp))
                    }
                }
            }
            Row {
                TextButton(enabled = state.currentIndex > 0 && !state.submitting, onClick = { model.move(-1) }) {
                    Text(stringResource(R.string.assessment_quiz_previous))
                }
                TextButton(
                    enabled = state.currentIndex < draft.questions.lastIndex && !state.submitting,
                    onClick = { model.move(1) },
                ) { Text(stringResource(R.string.assessment_quiz_next)) }
            }
            Text(stringResource(R.string.assessment_quiz_rule))
            Button(enabled = !state.submitting, onClick = model::submit) {
                Text(stringResource(if (state.error == QuizError.SUBMIT) R.string.assessment_retry else R.string.assessment_quiz_submit))
            }
        } else if (!state.loading && state.error != QuizError.LOAD) {
            val result = state.result
            if (result != null) {
                val score = result.score
                Text(
                    stringResource(R.string.assessment_quiz_score, score.correct, score.total, score.percent),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(stringResource(R.string.assessment_quiz_locked))
                if (model.canPublishEvents && !result.eventDelivered) {
                    TextButton(onClick = model::retryEvent) { Text(stringResource(R.string.assessment_retry_event)) }
                }
            }
            if (state.readyQuestions.isEmpty()) {
                Text(stringResource(R.string.assessment_quiz_empty))
            } else {
                if (state.sample && result == null) Text(stringResource(R.string.assessment_sample_questions))
                Button(onClick = { model.start() }) { Text(stringResource(R.string.assessment_start_quiz)) }
                if (!state.sample && sampleQuestions.isNotEmpty()) {
                    TextButton(onClick = { model.start(sampleOnly = true) }) {
                        Text(stringResource(R.string.assessment_start_sample_quiz))
                    }
                }
            }
            Text(stringResource(R.string.assessment_quiz_history), style = MaterialTheme.typography.titleMedium)
            if (state.history.isEmpty()) Text(stringResource(R.string.assessment_quiz_no_attempts))
            state.history.forEachIndexed { index, attempt ->
                TextButton(onClick = { model.show(attempt) }) {
                    Text(stringResource(R.string.assessment_quiz_attempt, index + 1, attempt.score.correct, attempt.score.total))
                }
            }
        }
    }
}
