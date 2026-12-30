package com.example.dailylearn.feature.groupchat.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.feature.groupchat.domain.ChatSnapshot
import com.example.dailylearn.feature.groupchat.domain.Conversation
import com.example.dailylearn.feature.groupchat.domain.GroupChatRepository
import com.example.dailylearn.feature.groupchat.domain.MessagePosition
import com.example.dailylearn.feature.groupchat.domain.PendingMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class ConversationListState(
    val loading: Boolean = true,
    val rooms: List<Conversation> = emptyList(),
    val error: ErrorCode? = null,
    val offline: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class ConversationListViewModel(val repository: GroupChatRepository) : ViewModel() {
    private val revision = MutableStateFlow(0)
    private val mutableOperationError = MutableStateFlow<ErrorCode?>(null)
    val operationError: StateFlow<ErrorCode?> = mutableOperationError.asStateFlow()
    private val mutableCreating = MutableStateFlow(false)
    val creating: StateFlow<Boolean> = mutableCreating.asStateFlow()
    val state: StateFlow<ConversationListState> = revision.flatMapLatest {
        repository.observeConversations().map { ConversationListState(loading = false, rooms = it.rooms, offline = it.offline) }
            .onStart { emit(ConversationListState()) }
            .catch { emit(ConversationListState(loading = false, error = it.chatError())) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConversationListState())

    init { retryPending() }
    fun retry() { revision.update { it + 1 } }
    fun retryPending() { viewModelScope.launch { attempt { repository.retryPending(); mutableOperationError.value = null } } }
    fun clearError() { mutableOperationError.value = null }
    fun create(title: String, members: String, requestId: String, onCreated: (String) -> Unit) {
        if (creating.value) return
        viewModelScope.launch {
            mutableCreating.value = true
            try {
                val id = repository.createConversation(title, members.split(',', '\n').map(String::trim).filter(String::isNotEmpty), requestId)
                mutableOperationError.value = null
                onCreated(id)
            } catch (failure: CancellationException) { throw failure }
            catch (failure: Exception) { mutableOperationError.value = failure.chatError() }
            finally { mutableCreating.value = false }
        }
    }

    private suspend fun attempt(block: suspend () -> Unit) {
        try { block() } catch (failure: CancellationException) { throw failure }
        catch (failure: Exception) { mutableOperationError.value = failure.chatError() }
    }
}

internal data class ChatRoomState(
    val loading: Boolean = true,
    val room: Conversation? = null,
    val snapshot: ChatSnapshot? = null,
    val pending: List<PendingMessage> = emptyList(),
    val error: ErrorCode? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
internal class ChatRoomViewModel(val repository: GroupChatRepository, private val roomId: String) : ViewModel() {
    private val revision = MutableStateFlow(0)
    private val mutableActionError = MutableStateFlow<ErrorCode?>(null)
    val actionError: StateFlow<ErrorCode?> = mutableActionError.asStateFlow()
    private val mutableSending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = mutableSending.asStateFlow()
    val state: StateFlow<ChatRoomState> = revision.flatMapLatest {
        combine(repository.observeConversation(roomId), repository.observeSnapshot(roomId), repository.observeOutbox(roomId)) { room, snapshot, pending ->
            ChatRoomState(false, room, snapshot, pending)
        }.onStart { emit(ChatRoomState()) }
            .catch { emit(ChatRoomState(loading = false, error = it.chatError())) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChatRoomState())

    fun retryLoading() { revision.update { it + 1 } }
    fun send(text: String, onAccepted: () -> Unit) {
        if (sending.value) return
        mutableSending.value = true
        action {
            try { repository.enqueue(roomId, text); onAccepted() }
            finally { mutableSending.value = false }
        }
    }
    fun retryMessage(messageId: String) = action { repository.retry(roomId, messageId) }
    fun markRead(position: MessagePosition) = action { repository.markRead(roomId, position) }
    private fun action(block: suspend () -> Unit) {
        viewModelScope.launch {
            try { block(); mutableActionError.value = null }
            catch (failure: CancellationException) { throw failure }
            catch (failure: Exception) { mutableActionError.value = failure.chatError() }
        }
    }
}

private fun Throwable.chatError(): ErrorCode = (this as? StudyDataException)?.code ?: ErrorCode.UNAVAILABLE
