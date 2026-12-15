package com.example.dailylearn.feature.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ChatEvent
import com.example.dailylearn.core.data.ChatRequest
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

internal data class ChatUiState(
    val input: String = "",
    val activeConversationId: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val conversations: List<ChatConversation> = emptyList(),
    val activeAssistant: AssistantProfile? = null,
    val streamingText: String = "",
    val isStreaming: Boolean = false,
    val error: ErrorCode? = null,
    val lastFailedMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class ChatViewModel(
    private val session: StudySession,
    private val chatStream: (ChatRequest) -> Flow<ChatEvent>,
    private val initialRequest: ChatRequest,
    private val chatDao: ChatHistoryDao,
    profileDao: AssistantProfileDao,
    private val recordEvent: suspend (LearningEvent) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val inputState = MutableStateFlow(initialRequest.message)
    private val activeConversationIdState = MutableStateFlow<String?>(null)
    private val streamingTextState = MutableStateFlow("")
    private val isStreamingState = MutableStateFlow(false)
    private val errorState = MutableStateFlow<ErrorCode?>(null)
    private val lastFailedMessageState = MutableStateFlow<String?>(null)

    private var streamJob: Job? = null

    private val conversationsFlow = chatDao.observeConversations(session.userId, session.workspaceId)
    private val activeAssistantFlow = profileDao.observeActiveProfile(session.userId, session.workspaceId)
    private val activeMessagesFlow = activeConversationIdState.flatMapLatest { id ->
        if (id == null) flowOf(emptyList())
        else chatDao.observeMessages(id, session.userId, session.workspaceId)
    }

    private val draftFlow = combine(
        inputState,
        activeConversationIdState,
        streamingTextState,
        isStreamingState,
        errorState,
    ) { input, conversationId, streamingText, isStreaming, error ->
        DraftSlice(input, conversationId, streamingText, isStreaming, error)
    }

    val state: StateFlow<ChatUiState> = combine(
        draftFlow,
        activeMessagesFlow,
        conversationsFlow,
        activeAssistantFlow,
        lastFailedMessageState,
    ) { draft, messages, conversations, assistant, failedMessage ->
        ChatUiState(
            input = draft.input,
            activeConversationId = draft.conversationId,
            messages = messages,
            conversations = conversations,
            activeAssistant = assistant,
            streamingText = draft.streamingText,
            isStreaming = draft.isStreaming,
            error = draft.error,
            lastFailedMessage = failedMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChatUiState(input = initialRequest.message),
    )

    fun onInputChanged(value: String) {
        inputState.value = value
        if (errorState.value == ErrorCode.INVALID_INPUT && value.isNotBlank()) {
            errorState.value = null
        }
    }

    fun send() {
        if (isStreamingState.value) return
        val prompt = inputState.value
        submitPrompt(prompt)
    }

    fun retry() {
        if (isStreamingState.value) return
        val prompt = lastFailedMessageState.value ?: inputState.value
        submitPrompt(prompt)
    }

    fun cancel() {
        streamJob?.cancel()
        streamJob = null
        isStreamingState.value = false
        streamingTextState.value = ""
    }

    fun startNewConversation() {
        if (isStreamingState.value) cancel()
        activeConversationIdState.value = null
        streamingTextState.value = ""
        errorState.value = null
        lastFailedMessageState.value = null
    }

    fun selectConversation(conversationId: String) {
        if (isStreamingState.value) cancel()
        activeConversationIdState.value = conversationId
        streamingTextState.value = ""
        errorState.value = null
        lastFailedMessageState.value = null
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            chatDao.deleteConversation(conversationId, session.userId, session.workspaceId)
            if (activeConversationIdState.value == conversationId) {
                activeConversationIdState.value = null
            }
        }
    }

    private fun submitPrompt(prompt: String) {
        val assistant = state.value.activeAssistant
        val scopedDocs = if (assistant != null && assistant.allowedDocumentIds.isNotEmpty()) {
            val intersection = initialRequest.documentIds.filter { it in assistant.allowedDocumentIds }
            intersection.ifEmpty { assistant.allowedDocumentIds }
        } else {
            initialRequest.documentIds
        }

        val request = initialRequest.copy(
            documentIds = scopedDocs,
            message = prompt,
            conversationId = activeConversationIdState.value,
            assistantInstructions = assistant?.buildInstructions(),
        )

        streamingTextState.value = ""
        errorState.value = null
        lastFailedMessageState.value = null
        isStreamingState.value = true

        streamJob = viewModelScope.launch {
            val buffer = StringBuilder()
            try {
                var completedConversationId: String? = null
                var completedCitations: List<Citation> = emptyList()
                chatStream(request).collect { event ->
                    when (event) {
                        is ChatEvent.TextDelta -> {
                            buffer.append(event.text)
                            streamingTextState.value = buffer.toString()
                        }
                        is ChatEvent.Completed -> {
                            completedConversationId = event.conversationId
                            completedCitations = event.citations
                        }
                    }
                }
                val finalAnswer = buffer.toString().trim()
                val currentActiveId = activeConversationIdState.value
                val conversationId = when {
                    currentActiveId != null -> completedConversationId ?: currentActiveId
                    completedConversationId != null &&
                        state.value.conversations.none { it.conversationId == completedConversationId } ->
                        completedConversationId
                    else -> UUID.randomUUID().toString()
                }
                val now = clock()
                val userMsgId = UUID.randomUUID().toString()
                val assistantMsgId = UUID.randomUUID().toString()
                val existingTitle = state.value.conversations
                    .firstOrNull { it.conversationId == conversationId }
                    ?.title
                    ?: prompt.trim().take(48)

                chatDao.recordTurn(
                    conversation = ChatConversationEntity(
                        conversationId = conversationId,
                        userId = session.userId,
                        workspaceId = session.workspaceId,
                        title = existingTitle,
                        assistantProfileId = assistant?.id,
                        assistantVersion = assistant?.currentVersion,
                        updatedAtMillis = now,
                    ),
                    userMessage = ChatMessageEntity(
                        messageId = userMsgId,
                        conversationId = conversationId,
                        userId = session.userId,
                        workspaceId = session.workspaceId,
                        sender = ChatSender.USER.name,
                        content = prompt.trim(),
                        citationsJson = "[]",
                        createdAtMillis = now,
                    ),
                    assistantMessage = ChatMessageEntity(
                        messageId = assistantMsgId,
                        conversationId = conversationId,
                        userId = session.userId,
                        workspaceId = session.workspaceId,
                        sender = ChatSender.ASSISTANT.name,
                        content = finalAnswer,
                        citationsJson = AssistantJsonCodec.encodeCitations(completedCitations),
                        createdAtMillis = now + 1,
                    ),
                )

                activeConversationIdState.value = conversationId
                streamingTextState.value = ""
                if (inputState.value == prompt) {
                    inputState.value = ""
                }
                runCatching {
                    recordEvent(
                        LearningEvent(
                            eventId = "f21-$assistantMsgId",
                            workspaceId = session.workspaceId,
                            featureId = "F21",
                            occurredAt = formatUtcIso(now),
                            topic = prompt.trim().take(60),
                        )
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: StudyDataException) {
                errorState.value = failure.code
                lastFailedMessageState.value = prompt
            } catch (_: Exception) {
                errorState.value = ErrorCode.UNAVAILABLE
                lastFailedMessageState.value = prompt
            } finally {
                isStreamingState.value = false
                streamJob = null
            }
        }
    }

    private fun formatUtcIso(millis: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT)
        formatter.timeZone = TimeZone.getTimeZone("UTC")
        return formatter.format(Date(millis))
    }

    private data class DraftSlice(
        val input: String,
        val conversationId: String?,
        val streamingText: String,
        val isStreaming: Boolean,
        val error: ErrorCode?,
    )
}
