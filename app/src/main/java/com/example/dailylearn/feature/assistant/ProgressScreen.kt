package com.example.dailylearn.feature.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen

@Composable
internal fun ProgressScreen(
    viewModel: ProgressViewModel,
    sampleReviewTopic: String?,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val summary = state.summary

    FeatureScreen(stringResource(R.string.assistant_progress_title), onBack) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ProgressPeriod.entries.forEach { period ->
                val labelRes = when (period) {
                    ProgressPeriod.WEEK -> R.string.assistant_period_week
                    ProgressPeriod.MONTH -> R.string.assistant_period_month
                    ProgressPeriod.ALL -> R.string.assistant_period_all
                }
                FilterChip(
                    selected = state.period == period,
                    onClick = { viewModel.selectPeriod(period) },
                    label = { Text(stringResource(labelRes)) },
                )
            }
        }

        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(
                        R.string.assistant_progress_flashcards_count,
                        summary.flashcardsReviewed,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(
                        R.string.assistant_progress_quizzes_count,
                        summary.quizzesSubmitted,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(
                        R.string.assistant_progress_tasks_count,
                        summary.tasksCompleted,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    stringResource(
                        R.string.assistant_progress_ai_count,
                        summary.problemsSolved + summary.tutorChats,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    stringResource(R.string.assistant_progress_streak, summary.streakDays),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(
                        R.string.assistant_progress_goal,
                        summary.goalCompleted,
                        summary.goalTarget,
                        summary.goalPercent,
                    ),
                    style = MaterialTheme.typography.titleSmall,
                )
                LinearProgressIndicator(
                    progress = { summary.goalPercent / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.adjustWeeklyGoal(-1) }) {
                        Text(stringResource(R.string.assistant_goal_decrease))
                    }
                    OutlinedButton(onClick = { viewModel.adjustWeeklyGoal(1) }) {
                        Text(stringResource(R.string.assistant_goal_increase))
                    }
                }
            }
        }

        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.assistant_progress_recommendation_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(recommendationText(summary.recommendation))
            }
        }

        if (sampleReviewTopic != null) {
            OutlinedButton(onClick = { viewModel.recordSampleReview(sampleReviewTopic) }) {
                Text(stringResource(R.string.assistant_record_sample_review))
            }
        }

        if (summary.topics.isNotEmpty()) {
            Text(stringResource(R.string.assistant_progress_topics), style = MaterialTheme.typography.titleMedium)
            summary.topics.forEach { topic ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.assistant_progress_topic_row, topic.topic, topic.count),
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        Text(stringResource(R.string.assistant_progress_events), style = MaterialTheme.typography.titleMedium)
        if (state.recentEvents.isEmpty()) {
            Text(stringResource(R.string.assistant_progress_empty))
        } else {
            state.recentEvents.forEach { event ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${event.featureId} · ${event.topic}", style = MaterialTheme.typography.titleSmall)
                        Text(event.occurredAt, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun recommendationText(recommendation: ProgressRecommendation): String = when (recommendation) {
    ProgressRecommendation.START_LEARNING -> stringResource(R.string.assistant_rec_start)
    ProgressRecommendation.REVIEW_FLASHCARDS -> stringResource(R.string.assistant_rec_flashcards)
    ProgressRecommendation.PRACTICE_QUIZ -> stringResource(R.string.assistant_rec_quiz)
    ProgressRecommendation.COMPLETE_PLANNED_TASKS -> stringResource(R.string.assistant_rec_tasks)
    ProgressRecommendation.USE_AI_TUTOR -> stringResource(R.string.assistant_rec_tutor)
    ProgressRecommendation.KEEP_STREAK -> stringResource(R.string.assistant_rec_keep_streak)
}
