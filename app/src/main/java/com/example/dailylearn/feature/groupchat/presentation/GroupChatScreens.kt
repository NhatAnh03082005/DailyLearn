package com.example.dailylearn.feature.groupchat.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.FeatureTopBar
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudySection
import com.example.dailylearn.feature.groupchat.domain.Conversation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import java.util.UUID

@Composable
internal fun ConversationListScreen(model: ConversationListViewModel, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val error by model.operationError.collectAsStateWithLifecycle()
    val creating by model.creating.collectAsStateWithLifecycle()
    val listError = state.error
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var createRequestId by rememberSaveable { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    FeatureScreen(stringResource(R.string.groupchat_title), onBack) {
        StudySection(stringResource(R.string.groupchat_list_heading), stringResource(R.string.groupchat_list_description))
        StudyPanel {
            Text(stringResource(R.string.groupchat_your_id), style = MaterialTheme.typography.labelLarge)
            Text(model.repository.userId, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { clipboard.setText(AnnotatedString(model.repository.userId)) }) {
                Text(stringResource(R.string.groupchat_copy_id))
            }
        }
        Button(onClick = { model.clearError(); createRequestId = UUID.randomUUID().toString(); showCreate = true }) {
            Text(stringResource(R.string.groupchat_create))
        }
        if (!showCreate) error?.let {
            ChatError(it)
            OutlinedButton(onClick = model::retryPending) { Text(stringResource(R.string.groupchat_retry)) }
        }
        if (state.offline) Text(stringResource(R.string.groupchat_offline), color = MaterialTheme.colorScheme.error)
        when {
            state.loading -> CircularProgressIndicator()
            listError != null -> {
                ChatError(listError)
                OutlinedButton(onClick = model::retry) { Text(stringResource(R.string.groupchat_retry)) }
            }
            state.rooms.isEmpty() -> Text(stringResource(R.string.groupchat_empty))
            else -> state.rooms.forEach { room -> ConversationRow(room, model, onOpen) }
        }
    }
    if (showCreate) {
        var title by rememberSaveable { mutableStateOf("") }
        var members by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (!creating) showCreate = false },
            title = { Text(stringResource(R.string.groupchat_create_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.groupchat_create_help))
                    OutlinedTextField(value = title, onValueChange = { title = it },
                        label = { Text(stringResource(R.string.groupchat_room_name)) }, singleLine = true)
                    OutlinedTextField(value = members, onValueChange = { members = it },
                        label = { Text(stringResource(R.string.groupchat_member_ids)) })
                    error?.let { ChatError(it) }
                }
            },
            confirmButton = {
                TextButton(enabled = !creating, onClick = { model.create(title, members, createRequestId) { id -> showCreate = false; onOpen(id) } }) {
                    Text(stringResource(R.string.groupchat_confirm_create))
                }
            },
            dismissButton = { TextButton(enabled = !creating, onClick = { showCreate = false }) { Text(stringResource(R.string.groupchat_cancel)) } },
        )
    }
}

@Composable
private fun ConversationRow(room: Conversation, model: ConversationListViewModel, onOpen: (String) -> Unit) {
    // Negative values distinguish loading and an unavailable count from zero unread.
    val unread by produceState(-1, room.id, model.repository) {
        try {
            model.repository.observeSnapshot(room.id).collect { value = it.unreadFor(model.repository.userId) }
        } catch (failure: CancellationException) { throw failure }
        catch (_: Exception) { value = -2 }
    }
    Surface(onClick = { onOpen(room.id) }, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(room.title, style = MaterialTheme.typography.titleMedium)
                Text(pluralStringResource(R.plurals.groupchat_members, room.members.size, room.members.size),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (unread == -2) {
                Text(stringResource(R.string.groupchat_unread_unavailable), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelSmall)
            } else if (unread > 0) {
                Text(pluralStringResource(R.plurals.groupchat_unread, unread, unread), color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
internal fun ChatRoomScreen(model: ChatRoomViewModel, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val actionError by model.actionError.collectAsStateWithLifecycle()
    val sending by model.sending.collectAsStateWithLifecycle()
    val roomError = state.error
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var draft by rememberSaveable { mutableStateOf("") }
    val lastPosition = state.snapshot?.messages?.lastOrNull()?.position
    val listState = rememberLazyListState()
    var initiallyScrolled by rememberSaveable { mutableStateOf(false) }
    var previousCount by rememberSaveable { mutableIntStateOf(0) }
    val displayedMessages = state.snapshot?.messages.orEmpty()
    val itemCount = displayedMessages.size + state.pending.count { row -> displayedMessages.none { it.id == row.id } }
    LaunchedEffect(itemCount) {
        val layout = listState.layoutInfo
        val nearBottom = (layout.visibleItemsInfo.lastOrNull()?.index ?: 0) >= layout.totalItemsCount - 2
        if (itemCount > 0 && (!initiallyScrolled || (itemCount > previousCount && nearBottom))) {
            val total = snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it >= itemCount }
            listState.scrollToItem(total - 1)
            initiallyScrolled = true
        }
        previousCount = itemCount
    }
    LaunchedEffect(lastPosition, lifecycle, state.snapshot?.offline) {
        if (lifecycle.isAtLeast(Lifecycle.State.RESUMED) && lastPosition != null && state.snapshot?.offline == false) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.any { it.key == lastPosition.messageId } }
                .distinctUntilChanged().filter { it }.first()
            model.markRead(lastPosition)
        }
    }
    Scaffold(topBar = { FeatureTopBar(state.room?.title ?: stringResource(R.string.groupchat_room), onBack) },
        bottomBar = {
            if (state.room != null && state.error == null) {
                Row(Modifier.fillMaxWidth().imePadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom) {
                    OutlinedTextField(value = draft, onValueChange = { draft = it }, modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.groupchat_message_hint)) }, maxLines = 5, enabled = !sending)
                    Button(enabled = draft.isNotBlank() && !sending, onClick = { model.send(draft) { draft = "" } }) {
                        Text(stringResource(R.string.groupchat_send))
                    }
                }
            }
        }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)) {
            when {
                state.loading -> item { CircularProgressIndicator() }
                roomError != null -> item {
                    ChatError(roomError)
                    OutlinedButton(onClick = model::retryLoading) { Text(stringResource(R.string.groupchat_retry)) }
                }
                else -> {
                    if (state.snapshot?.offline == true) item { Text(stringResource(R.string.groupchat_offline), color = MaterialTheme.colorScheme.error) }
                    actionError?.let { error -> item { ChatError(error) } }
                    val messages = state.snapshot?.messages.orEmpty()
                    val pending = state.pending.filter { row -> messages.none { it.id == row.id } }
                    if (messages.isEmpty() && pending.isEmpty()) item { Text(stringResource(R.string.groupchat_room_empty)) }
                    items(messages, key = { it.id }) { message ->
                        MessageBubble(message.text, message.senderId == model.repository.userId,
                            if (message.senderId == model.repository.userId) stringResource(R.string.groupchat_you) else message.senderId)
                    }
                    items(pending, key = { it.id }) { message ->
                        MessageBubble(message.text, true,
                            stringResource(if (message.error == null) R.string.groupchat_sending else R.string.groupchat_failed))
                        if (message.error != null) {
                            ChatError(message.error)
                            TextButton(onClick = { model.retryMessage(message.id) }) { Text(stringResource(R.string.groupchat_retry)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(text: String, mine: Boolean, label: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(shape = MaterialTheme.shapes.large,
            color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(text, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun ChatError(code: ErrorCode) {
    val overrideMessage = when (code) {
        ErrorCode.CONFLICT -> R.string.groupchat_error_conflict
        ErrorCode.NOT_FOUND -> R.string.groupchat_error_not_found
        else -> null
    }
    StudyError(code, overrideMessage)
}
