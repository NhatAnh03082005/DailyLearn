package com.example.dailylearn.feature.assessment

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.dailylearn.R
import com.example.dailylearn.core.data.AiGateway
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.Solution
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.domain.repository.FlashcardDraftBatch
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.assessment.presentation.ExerciseMathText
import com.example.dailylearn.feature.assessment.presentation.SolutionDraftAction

@Composable
internal fun AssessmentScreen(
    ai: AiGateway,
    initialRequest: SolveRequest,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
    onSaveCitation: ((Citation) -> Unit)? = null,
    assessmentLinks: @Composable ColumnScope.() -> Unit = {},
) {
    AssessmentScreen(
        initialRequest, ai::solve, onOpenCitation, onBack, fixtureMode = true,
        onSaveCitation = onSaveCitation, assessmentLinks = assessmentLinks,
    )
}

@Composable
internal fun AssessmentScreen(
    initialRequest: SolveRequest,
    solve: suspend (SolveRequest) -> Solution,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
    fixtureMode: Boolean,
    userId: String? = null,
    eventSink: LearningEventSink? = null,
    eventOutbox: SolveEventOutbox? = null,
    solverScope: String = "",
    onSaveCitation: ((Citation) -> Unit)? = null,
    sourceInput: (@Composable (Boolean) -> Unit)? = null,
    questionInput: (@Composable (Boolean, (String) -> Unit) -> Unit)? = null,
    onQuestionChanged: (String) -> Unit = {},
    hint: (suspend (SolveRequest) -> String)? = null,
    onReviewFlashcards: (suspend (FlashcardDraftBatch) -> Unit)? = null,
    onOpenCommunityDraft: (suspend (CommunityDraft) -> Unit)? = null,
    assessmentLinks: @Composable ColumnScope.() -> Unit = {},
) {
    val key = (listOf(userId.orEmpty(), initialRequest.workspaceId, fixtureMode.toString(), solverScope) +
        initialRequest.documentIds).joinToString("") { "${it.length}:$it" }
    val model = viewModel(key = key) { SolveViewModel(initialRequest, solve, eventSink, userId, eventOutbox, hint) }
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(model) {
        if (sourceInput != null) model.edit(initialRequest.question)
    }
    val edit: (String) -> Unit = { question ->
        model.edit(question)
        onQuestionChanged(question)
    }
    DisposableEffect(model) {
        onDispose { model.cancel() }
    }
    val fromImage = questionInput != null
    val title = if (fromImage) R.string.assessment_image_solve else R.string.feature_assessment
    FeatureScreen(stringResource(title), onBack) {
        if (!fromImage) {
            Text(stringResource(R.string.assessment_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (fixtureMode) Text(stringResource(R.string.mock_ai_label))
        questionInput?.invoke(state.loading, edit)
        OutlinedTextField(
            value = state.question,
            onValueChange = edit,
            label = {
                Text(stringResource(if (fromImage) R.string.assessment_recognized_text else R.string.exercise_question))
            },
            modifier = Modifier.fillMaxWidth(),
            isError = state.error == ErrorCode.INVALID_INPUT,
        )
        if (hint != null && state.hint == null && state.solution == null) {
            Button(enabled = !state.loading, onClick = model::requestHint, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.assessment_hint_request))
            }
        }
        state.hint?.let { content ->
            StudyPanel {
                Text(stringResource(R.string.assessment_hint_title), style = MaterialTheme.typography.titleMedium)
                ExerciseMathText(content)
            }
        }
        if (hint == null || state.hint != null || state.hintFailed) Button(
            enabled = !state.loading && state.solution == null,
            onClick = model::submit,
            modifier = Modifier.fillMaxWidth(),
        ) {
            val action = when {
                hint != null -> R.string.assessment_show_solution
                fromImage -> R.string.assessment_solve_from_image
                fixtureMode -> R.string.solve_exercise
                else -> R.string.assessment_solve_live
            }
            Text(stringResource(action))
        }
        if (state.loading) {
            CircularProgressIndicator()
            TextButton(onClick = model::cancel) { Text(stringResource(R.string.assessment_cancel)) }
        }
        state.error?.let {
            if (it == ErrorCode.NOT_FOUND && !fixtureMode) {
                Text(stringResource(R.string.assessment_source_unavailable), color = MaterialTheme.colorScheme.error)
            } else StudyError(it)
        }
        state.solution?.let { result ->
            StudyPanel {
                ExerciseMathText(stringResource(R.string.exercise_answer, result.answer), style = MaterialTheme.typography.titleLarge)
                result.steps.forEach { ExerciseMathText(it) }
                if (!fixtureMode) {
                    SolutionDraftAction(
                        state.question, (listOf(result.answer) + result.steps).joinToString("\n"),
                        onReviewFlashcards, onOpenCommunityDraft,
                    )
                }
                result.citations.forEach { citation ->
                    CitationLink(citation, onOpenCitation)
                    onSaveCitation?.let { save ->
                        TextButton(onClick = { save(citation) }) {
                            Text(stringResource(R.string.collection_add))
                        }
                    }
                }
            }
        }
        if (state.eventPending) {
            TextButton(onClick = model::retryEvent) { Text(stringResource(R.string.assessment_retry_event)) }
        }
        sourceInput?.invoke(state.loading)
        assessmentLinks()
    }
}
