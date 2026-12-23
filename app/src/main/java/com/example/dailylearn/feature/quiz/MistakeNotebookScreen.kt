package com.example.dailylearn.feature.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureTopBar
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.core.ui.StudyPanel

@Composable
internal fun MistakeNotebookScreen(
    viewModel: QuizPackViewModel,
    onRetryInQuiz: (List<MistakeEntry>) -> Unit,
    onOpenCitation: (Citation) -> Unit,
    onAskCommunity: (subject: String, title: String, body: String) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showResolved by remember { mutableStateOf(false) }
    var topicFilter by remember { mutableStateOf<String?>(null) }
    var cardDraft by remember { mutableStateOf<ApprovedQuestion?>(null) }

    val topics = state.mistakes.map { it.question.topic }.distinct()
    val filtered = state.mistakes.filter { entry ->
        (showResolved || !entry.resolved) && (topicFilter == null || entry.question.topic == topicFilter)
    }
    val unresolvedFiltered = filtered.filterNot { it.resolved }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { FeatureTopBar(stringResource(R.string.viet_mistake_notebook_title), onBack) },
    ) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.error?.let { err ->
                item(key = "error") { StudyError(err) }
            }

            if (state.flashcardSavedNotice) {
                item(key = "card-notice") {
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
            }

            item(key = "filters") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = showResolved,
                        onClick = { showResolved = !showResolved },
                        label = { Text(stringResource(R.string.viet_show_resolved)) },
                    )
                    FilterChip(
                        selected = topicFilter == null,
                        onClick = { topicFilter = null },
                        label = { Text(stringResource(R.string.viet_filter_all_topics)) },
                    )
                    topics.forEach { topic ->
                        FilterChip(
                            selected = topicFilter == topic,
                            onClick = { topicFilter = topic },
                            label = { Text(topic) },
                        )
                    }
                }
            }

            if (unresolvedFiltered.isNotEmpty()) {
                item(key = "retry-all") {
                    Button(
                        onClick = { onRetryInQuiz(unresolvedFiltered) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.viet_retry_wrong_questions, unresolvedFiltered.size))
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty") {
                    StudyPanel {
                        Text(stringResource(R.string.viet_mistakes_empty))
                    }
                }
            } else {
                items(filtered, key = { it.questionId }) { entry ->
                    val q = entry.question
                    val wrongText = q.optionText(entry.lastSelectedOptionId)
                        ?: stringResource(R.string.viet_unanswered)
                    val correctText = q.optionText(q.correctOptionId).orEmpty()
                    StudyPanel {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(q.topic, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(
                                if (entry.resolved) stringResource(R.string.viet_mistake_resolved)
                                else stringResource(R.string.viet_mistake_wrong_count, entry.wrongCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (entry.resolved) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.error,
                            )
                        }
                        Text(q.prompt, style = MaterialTheme.typography.titleSmall)
                        if (!entry.resolved) {
                            Text(
                                stringResource(R.string.viet_your_answer, wrongText),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text(
                            stringResource(R.string.viet_correct_answer, correctText),
                            color = MaterialTheme.colorScheme.tertiary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            stringResource(R.string.viet_explanation, q.explanation),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        q.citation?.let { CitationLink(it, onOpenCitation) }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { cardDraft = q }) {
                                Text(stringResource(R.string.viet_create_flashcard))
                            }
                            TextButton(
                                onClick = {
                                    onAskCommunity(
                                        q.topic,
                                        q.prompt.take(100),
                                        "${q.prompt}\n\n${q.explanation}",
                                    )
                                }
                            ) { Text(stringResource(R.string.viet_ask_community)) }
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
