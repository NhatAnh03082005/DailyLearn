package com.example.dailylearn.feature.assessment

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.dailylearn.R
import com.example.dailylearn.core.data.AiGateway
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.Solution
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import kotlinx.coroutines.launch

@Composable
internal fun AssessmentScreen(
    ai: AiGateway,
    initialRequest: SolveRequest,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
    onSaveCitation: (Citation) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var question by rememberSaveable { mutableStateOf(initialRequest.question) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<ErrorCode?>(null) }
    var solution by remember { mutableStateOf<Solution?>(null) }
    FeatureScreen(stringResource(R.string.feature_assessment), onBack) {
        Text(stringResource(R.string.mock_ai_label))
        OutlinedTextField(
            value = question,
            onValueChange = { question = it },
            label = { Text(stringResource(R.string.exercise_question)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            enabled = !loading,
            onClick = {
                loading = true
                error = null
                solution = null
                scope.launch {
                    try {
                        solution = ai.solve(initialRequest.copy(question = question))
                    } catch (failure: StudyDataException) {
                        error = failure.code
                    } finally {
                        loading = false
                    }
                }
            },
        ) {
            Text(stringResource(R.string.solve_exercise))
        }
        if (loading) CircularProgressIndicator()
        error?.let { StudyError(it) }
        solution?.let { result ->
            Text(stringResource(R.string.exercise_answer, result.answer), style = MaterialTheme.typography.titleLarge)
            result.steps.forEach { Text(it) }
            result.citations.forEach {
                CitationLink(it, onOpenCitation)
                TextButton(onClick = { onSaveCitation(it) }) {
                    Text(stringResource(R.string.collection_add))
                }
            }
        }
    }
}
