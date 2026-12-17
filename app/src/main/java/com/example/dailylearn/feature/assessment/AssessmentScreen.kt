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
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudyError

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
    assessmentLinks: @Composable ColumnScope.() -> Unit = {},
) {
    val key = (listOf(userId.orEmpty(), initialRequest.workspaceId, fixtureMode.toString(), solverScope) +
        initialRequest.documentIds).joinToString("") { "${it.length}:$it" }
    val model = viewModel(key = key) { SolveViewModel(initialRequest, solve, eventSink, userId, eventOutbox) }
    val state by model.state.collectAsStateWithLifecycle()
    DisposableEffect(model) {
        onDispose { model.cancel() }
    }
    FeatureScreen(stringResource(R.string.feature_assessment), onBack) {
        Text(stringResource(R.string.assessment_intro), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (fixtureMode) Text(stringResource(R.string.mock_ai_label))
        OutlinedTextField(
            value = state.question,
            onValueChange = model::edit,
            label = { Text(stringResource(R.string.exercise_question)) },
            modifier = Modifier.fillMaxWidth(),
            isError = state.error == ErrorCode.INVALID_INPUT,
        )
        Button(
            enabled = !state.loading && state.solution == null,
            onClick = model::submit,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.solve_exercise))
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
                Text(stringResource(R.string.exercise_answer, result.answer), style = MaterialTheme.typography.titleLarge)
                result.steps.forEach { Text(it) }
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
        assessmentLinks()
    }
}
