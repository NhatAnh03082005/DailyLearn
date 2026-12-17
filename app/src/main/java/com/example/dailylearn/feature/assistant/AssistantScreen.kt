package com.example.dailylearn.feature.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudySection
import com.example.dailylearn.core.ui.StudyError

@Composable
internal fun AssistantScreen(
    viewModel: ChatViewModel,
    fixtureMode: Boolean,
    onOpenCitation: (Citation) -> Unit,
    onSaveCitation: (Citation) -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenQuotaPreview: () -> Unit,
    onOpenDevicesPreview: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    FeatureScreen(stringResource(R.string.feature_assistant), onBack) {
        if (state.messages.isEmpty() && state.streamingText.isEmpty()) {
            Text(stringResource(R.string.assistant_start_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (fixtureMode) {
            Text(stringResource(R.string.mock_ai_label), style = MaterialTheme.typography.labelLarge)
        }

        state.activeAssistant?.let { assistant ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(
                            R.string.assistant_active_badge,
                            assistant.name,
                            assistant.currentVersion,
                        ),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        stringResource(
                            R.string.assistant_profile_meta,
                            roleLabel(assistant.role),
                            styleLabel(assistant.responseStyle),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        OutlinedTextField(
            value = state.input,
            onValueChange = viewModel::onInputChanged,
            label = { Text(stringResource(R.string.chat_message)) },
            modifier = Modifier.fillMaxWidth(),
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                enabled = !state.isStreaming,
                onClick = viewModel::send,
            ) {
                Text(stringResource(R.string.chat_send))
            }
            if (state.isStreaming) {
                OutlinedButton(onClick = viewModel::cancel) {
                    Text(stringResource(R.string.cancel))
                }
            }
            if (state.activeConversationId != null && !state.isStreaming) {
                TextButton(onClick = viewModel::startNewConversation) {
                    Text(stringResource(R.string.assistant_new_conversation))
                }
            }
        }

        if (state.isStreaming && state.streamingText.isEmpty()) {
            CircularProgressIndicator()
        }

        if (state.streamingText.isNotEmpty()) {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Text(state.streamingText, Modifier.padding(14.dp))
            }
        }

        state.error?.let { error ->
            StudyError(error)
            if (state.lastFailedMessage != null && !state.isStreaming) {
                OutlinedButton(onClick = viewModel::retry) {
                    Text(stringResource(R.string.assistant_retry))
                }
            }
        }

        state.messages.forEach { message ->
            MessageTurnCard(
                message = message,
                onOpenCitation = onOpenCitation,
                onSaveCitation = onSaveCitation,
            )
        }

        StudyPanel {
            StudySection(stringResource(R.string.assistant_tools_heading))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenProfiles) {
                    Text(stringResource(R.string.assistant_profiles_title))
                }
                OutlinedButton(onClick = onOpenProgress) {
                    Text(stringResource(R.string.assistant_progress_title))
                }
                OutlinedButton(onClick = onOpenQuotaPreview) {
                    Text(stringResource(R.string.assistant_quota_title))
                }
                OutlinedButton(onClick = onOpenDevicesPreview) {
                    Text(stringResource(R.string.assistant_devices_title))
                }
            }
        }

        if (state.conversations.isNotEmpty()) {
            Text(
                stringResource(R.string.assistant_conversation_history),
                style = MaterialTheme.typography.titleMedium,
            )
            state.conversations.forEach { conversation ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(Modifier.weight(1f)) {
                            TextButton(onClick = { viewModel.selectConversation(conversation.conversationId) }) {
                                Text(conversation.title)
                            }
                        }
                        TextButton(onClick = { viewModel.deleteConversation(conversation.conversationId) }) {
                            Text(stringResource(R.string.assistant_delete))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageTurnCard(
    message: ChatMessage,
    onOpenCitation: (Citation) -> Unit,
    onSaveCitation: (Citation) -> Unit,
) {
    val labelRes = if (message.sender == ChatSender.USER) {
        R.string.assistant_sender_user
    } else {
        R.string.assistant_sender_ai
    }
    val isUser = message.sender == ChatSender.USER
    val colors = MaterialTheme.colorScheme
    StudyPanel(color = if (isUser) colors.primaryContainer else colors.surface) {
        val foreground = if (isUser) colors.onPrimaryContainer else colors.onSurface
        Text(stringResource(labelRes), style = MaterialTheme.typography.labelLarge, color = foreground)
        Text(message.content, style = MaterialTheme.typography.bodyLarge, color = foreground)
        message.citations.forEach { citation ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CitationLink(citation, onOpenCitation)
                TextButton(onClick = { onSaveCitation(citation) }) {
                    Text(stringResource(R.string.collection_add))
                }
            }
        }
    }
}

@Composable
internal fun roleLabel(role: AssistantRole): String = when (role) {
    AssistantRole.TUTOR -> stringResource(R.string.assistant_role_tutor)
    AssistantRole.SOCRATIC -> stringResource(R.string.assistant_role_socratic)
    AssistantRole.EXAM_COACH -> stringResource(R.string.assistant_role_exam_coach)
}

@Composable
internal fun styleLabel(style: ResponseStyle): String = when (style) {
    ResponseStyle.CONCISE -> stringResource(R.string.assistant_style_concise)
    ResponseStyle.DETAILED -> stringResource(R.string.assistant_style_detailed)
    ResponseStyle.STEP_BY_STEP -> stringResource(R.string.assistant_style_step_by_step)
    ResponseStyle.SOCRATIC -> stringResource(R.string.assistant_style_socratic)
}
