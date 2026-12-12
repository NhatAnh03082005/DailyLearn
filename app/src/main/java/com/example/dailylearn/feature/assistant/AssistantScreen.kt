package com.example.dailylearn.feature.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.data.AiGateway
import com.example.dailylearn.core.data.ChatEvent
import com.example.dailylearn.core.data.ChatRequest
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun AssistantScreen(
    ai: AiGateway,
    initialRequest: ChatRequest,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
    onSaveCitation: (Citation) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var message by rememberSaveable { mutableStateOf(initialRequest.message) }
    var job by remember { mutableStateOf<Job?>(null) }
    var answer by remember { mutableStateOf("") }
    var citations by remember { mutableStateOf(emptyList<Citation>()) }
    var error by remember { mutableStateOf<ErrorCode?>(null) }
    FeatureScreen(stringResource(R.string.feature_assistant), onBack) {
        Text(stringResource(R.string.mock_ai_label))
        OutlinedTextField(
            value = message,
            onValueChange = { message = it },
            label = { Text(stringResource(R.string.chat_message)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                enabled = job == null,
                onClick = {
                    answer = ""
                    citations = emptyList()
                    error = null
                    job = scope.launch(start = CoroutineStart.LAZY) {
                        try {
                            ai.chat(initialRequest.copy(message = message)).collect { event ->
                                when (event) {
                                    is ChatEvent.TextDelta -> answer += event.text
                                    is ChatEvent.Completed -> citations = event.citations
                                }
                            }
                        } catch (failure: StudyDataException) {
                            error = failure.code
                        } finally {
                            job = null
                        }
                    }
                    job?.start()
                },
            ) {
                Text(stringResource(R.string.chat_send))
            }
            if (job != null) {
                OutlinedButton(onClick = { job?.cancel() }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
        if (job != null && answer.isEmpty()) CircularProgressIndicator()
        if (answer.isNotEmpty()) Text(answer)
        error?.let { StudyError(it) }
        citations.forEach {
            CitationLink(it, onOpenCitation)
            TextButton(onClick = { onSaveCitation(it) }) { Text(stringResource(R.string.collection_add)) }
        }
    }
}
