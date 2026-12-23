package com.example.dailylearn.feature.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.core.ui.StudyGlyph
import com.example.dailylearn.core.ui.StudyIcon
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudySection

@Composable
internal fun ApprovedQuizScreen(
    viewModel: QuizPackViewModel,
    onOpenCitation: (Citation) -> Unit,
    onOpenMistakes: () -> Unit,
    onAskCommunity: (subject: String, title: String, body: String) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var cardDraft by remember { mutableStateOf<ApprovedQuestion?>(null) }

    FeatureScreen(stringResource(R.string.viet_approved_quiz_title), onBack) {
        state.error?.let { StudyError(it) }
        if (state.flashcardSavedNotice) {
            StudyPanel(color = MaterialTheme.colorScheme.tertiaryContainer) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.viet_flashcard_created),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    TextButton(onClick = viewModel::clearFlashcardNotice) {
                        Text(stringResource(R.string.viet_cancel))
                    }
                }
            }
        }

        val active = state.activeSession
        val result = state.lastResult
        when {
            active != null -> {
                ActiveQuizContent(
                    session = active,
                    submitting = state.submitting,
                    onChoose = viewModel::chooseOption,
                    onMove = viewModel::move,
                    onSubmit = viewModel::submitQuiz,
                    onAbandon = viewModel::abandonQuiz,
                )
            }
            result != null -> {
                QuizResultContent(
                    attempt = result,
                    onOpenCitation = onOpenCitation,
                    onRetryWrong = {
                        val wrongIds = result.wrongAnswers.map(QuizAnswerRecord::questionId).toSet()
                        val wrongMistakes = result.questions
                            .filter { it.questionId in wrongIds }
                            .map { q ->
                                MistakeEntry(
                                    questionId = q.questionId,
                                    packId = result.packId,
                                    packVersion = result.packVersion,
                                    question = q,
                                    lastSelectedOptionId = result.answers.firstOrNull { it.questionId == q.questionId }?.selectedOptionId,
                                    wrongCount = 1,
                                    resolved = false,
                                    updatedAtMillis = result.submittedAtMillis,
                                )
                            }
                        viewModel.startMistakeRetry(wrongMistakes)
                    },
                    onCreateCard = { cardDraft = it },
                    onAskCommunity = onAskCommunity,
                    onDone = viewModel::dismissResult,
                )
            }
            else -> {
                val pack = state.selectedPack
                if (pack != null) {
                    StudyPanel {
                        Text(pack.title, style = MaterialTheme.typography.titleLarge)
                        Text(
                            stringResource(R.string.viet_pack_version, pack.version, pack.questions.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            stringResource(R.string.viet_pack_source, pack.sourceTitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(R.string.viet_pack_license, pack.license),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.selectedTopic == null,
                            onClick = { viewModel.selectTopic(null) },
                            label = { Text(stringResource(R.string.viet_filter_all_topics)) },
                        )
                        pack.topics().forEach { topic ->
                            FilterChip(
                                selected = state.selectedTopic == topic,
                                onClick = { viewModel.selectTopic(topic) },
                                label = { Text(topic) },
                            )
                        }
                    }

                    FilterChip(
                        selected = state.shuffleOptions,
                        onClick = viewModel::toggleShuffle,
                        leadingIcon = { StudyIcon(StudyGlyph.SHUFFLE) },
                        label = { Text(stringResource(R.string.viet_shuffle_options)) },
                    )

                    Button(
                        onClick = viewModel::startQuiz,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.viet_start_approved_quiz))
                    }
                }

                if (state.unresolvedMistakes.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { viewModel.startMistakeRetry() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.viet_retry_wrong_questions, state.unresolvedMistakes.size))
                    }
                    TextButton(onClick = onOpenMistakes) {
                        Text(stringResource(R.string.viet_mistake_notebook_title))
                    }
                }

                if (state.attempts.isNotEmpty()) {
                    StudySection(stringResource(R.string.viet_attempt_history))
                    state.attempts.take(10).forEach { attempt ->
                        OutlinedButton(
                            onClick = { viewModel.viewAttempt(attempt) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) {
                            Text(
                                stringResource(
                                    R.string.viet_attempt_row,
                                    attempt.packVersion,
                                    attempt.correctCount,
                                    attempt.totalCount,
                                    attempt.percent,
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    cardDraft?.let { question ->
        CreateCardFromQuestionDialog(
            question = question,
            onDismiss = { cardDraft = null },
            onSave = { front, back ->
                viewModel.saveFlashcard(front, back, question.citation)
                cardDraft = null
            },
        )
    }
}

@Composable
private fun ActiveQuizContent(
    session: ActiveQuizSession,
    submitting: Boolean,
    onChoose: (String, String) -> Unit,
    onMove: (Int) -> Unit,
    onSubmit: () -> Unit,
    onAbandon: () -> Unit,
) {
    val question = session.currentQuestion
    val options = session.displayedOptions[question.questionId] ?: question.options
    val selected = session.selectedOptionIds[question.questionId]
    val progress = (session.currentIndex + 1).toFloat() / session.questions.size.toFloat()

    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.viet_quiz_progress, session.currentIndex + 1, session.questions.size),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(enabled = !submitting, onClick = onAbandon) {
            Text(stringResource(R.string.viet_cancel))
        }
    }
    StudyPanel {
        Text(question.topic, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(question.prompt, style = MaterialTheme.typography.titleLarge)
    }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            val isSelected = selected == option.id
            StudyPanel(
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .selectable(
                        selected = isSelected,
                        onClick = { onChoose(question.questionId, option.id) },
                        enabled = !submitting,
                        role = Role.RadioButton,
                    ),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(selected = isSelected, onClick = null, enabled = !submitting)
                    Text(option.text, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        OutlinedButton(
            enabled = session.currentIndex > 0 && !submitting,
            onClick = { onMove(-1) },
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.assessment_quiz_previous)) }

        if (session.currentIndex < session.questions.lastIndex) {
            Button(
                enabled = !submitting,
                onClick = { onMove(1) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.assessment_quiz_next)) }
        } else {
            Button(
                enabled = !submitting,
                onClick = onSubmit,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.viet_quiz_submit)) }
        }
    }
}

@Composable
private fun QuizResultContent(
    attempt: ApprovedQuizAttempt,
    onOpenCitation: (Citation) -> Unit,
    onRetryWrong: () -> Unit,
    onCreateCard: (ApprovedQuestion) -> Unit,
    onAskCommunity: (subject: String, title: String, body: String) -> Unit,
    onDone: () -> Unit,
) {
    StudyPanel(
        color = if (attempt.qualifiesForStudyDay) MaterialTheme.colorScheme.tertiaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            stringResource(R.string.viet_quiz_result_score, attempt.correctCount, attempt.totalCount, attempt.percent),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            if (attempt.qualifiesForStudyDay) stringResource(R.string.viet_flame_lit_today)
            else stringResource(R.string.viet_quiz_zero_answered),
            style = MaterialTheme.typography.bodyMedium,
        )
    }

    val wrong = attempt.wrongAnswers
    if (wrong.isEmpty()) {
        StudyPanel {
            Text(stringResource(R.string.viet_quiz_all_correct), style = MaterialTheme.typography.titleMedium)
        }
    } else {
        StudySection(stringResource(R.string.viet_quiz_wrong_heading, wrong.size))
        Button(
            onClick = onRetryWrong,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.viet_retry_wrong_questions, wrong.size)) }

        val questionMap = attempt.questions.associateBy(ApprovedQuestion::questionId)
        wrong.forEach { rec ->
            val question = questionMap[rec.questionId] ?: return@forEach
            val chosenText = question.optionText(rec.selectedOptionId)
                ?: stringResource(R.string.viet_unanswered)
            val correctText = question.optionText(question.correctOptionId).orEmpty()
            StudyPanel {
                Text(question.prompt, style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.viet_your_answer, chosenText),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.viet_correct_answer, correctText),
                    color = MaterialTheme.colorScheme.tertiary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    stringResource(R.string.viet_explanation, question.explanation),
                    style = MaterialTheme.typography.bodySmall,
                )
                question.citation?.let { CitationLink(it, onOpenCitation) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onCreateCard(question) }) {
                        Text(stringResource(R.string.viet_create_flashcard))
                    }
                    TextButton(
                        onClick = {
                            onAskCommunity(
                                question.topic,
                                question.prompt.take(100),
                                "${question.prompt}\n\n${question.explanation}",
                            )
                        }
                    ) { Text(stringResource(R.string.viet_ask_community)) }
                }
            }
        }
    }

    OutlinedButton(
        onClick = onDone,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) { Text(stringResource(R.string.back)) }
}

@Composable
internal fun CreateCardFromQuestionDialog(
    question: ApprovedQuestion,
    onDismiss: () -> Unit,
    onSave: (front: String, back: String) -> Unit,
) {
    val defaultAnswer = buildString {
        append(question.optionText(question.correctOptionId).orEmpty())
        if (question.explanation.isNotBlank()) {
            append("\n")
            append(question.explanation)
        }
    }
    var front by remember(question.questionId) { mutableStateOf(question.prompt) }
    var back by remember(question.questionId) { mutableStateOf(defaultAnswer) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.viet_create_flashcard)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = front,
                    onValueChange = { front = it },
                    label = { Text(stringResource(R.string.viet_card_question_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = back,
                    onValueChange = { back = it },
                    label = { Text(stringResource(R.string.viet_card_answer_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = front.isNotBlank() && back.isNotBlank(),
                onClick = { onSave(front, back) },
            ) { Text(stringResource(R.string.viet_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.viet_cancel)) }
        },
    )
}
