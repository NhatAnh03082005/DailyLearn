package com.example.dailylearn.feature.groupchat

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.feature.groupchat.domain.ChatSnapshot
import com.example.dailylearn.feature.groupchat.domain.Conversation
import com.example.dailylearn.feature.groupchat.domain.ConversationListing
import com.example.dailylearn.feature.groupchat.domain.GroupChatRepository
import com.example.dailylearn.feature.groupchat.domain.MessagePosition
import com.example.dailylearn.feature.groupchat.domain.PendingMessage
import com.example.dailylearn.feature.groupchat.presentation.ChatRoomScreen
import com.example.dailylearn.feature.groupchat.presentation.ChatRoomViewModel
import com.example.dailylearn.feature.groupchat.presentation.ConversationListScreen
import com.example.dailylearn.feature.groupchat.presentation.ConversationListViewModel
import com.example.dailylearn.ui.theme.DailyLearnTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GroupChatUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun createsAConversationFromTheList() {
        val fake = FakeChat()
        val model = ConversationListViewModel(fake)
        var opened: String? = null
        compose.setContent { DailyLearnTheme { ConversationListScreen(model, {}, { opened = it }) } }
        compose.onNodeWithText(context.getString(R.string.groupchat_empty)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.groupchat_create)).performClick()
        compose.onNodeWithText(context.getString(R.string.groupchat_room_name)).performTextInput("Study partners")
        compose.onNodeWithText(context.getString(R.string.groupchat_member_ids)).performTextInput("bob,charlie")
        compose.onNodeWithText(context.getString(R.string.groupchat_confirm_create), substring = false).performClick()
        compose.waitUntil(5_000) { opened == "new-room" }
        assertEquals(listOf("bob", "charlie"), fake.createdMembers)
    }

    @Test fun sendsAndShowsAPendingMessage() {
        val fake = FakeChat()
        val model = ChatRoomViewModel(fake, "room")
        compose.setContent { DailyLearnTheme { ChatRoomScreen(model, {}) } }
        compose.onNodeWithText(context.getString(R.string.groupchat_room_empty)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.groupchat_message_hint)).performTextInput("See you tomorrow")
        compose.onNodeWithText(context.getString(R.string.groupchat_send)).performClick()
        compose.onNodeWithText("See you tomorrow").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.groupchat_sending)).assertIsDisplayed()
    }

    @Test fun showsChatSpecificConflictInsteadOfLibraryError() {
        val fake = FakeChat()
        fake.failMessage()
        val model = ChatRoomViewModel(fake, "room")
        compose.setContent { DailyLearnTheme { ChatRoomScreen(model, {}) } }
        compose.onNodeWithText(context.getString(R.string.groupchat_error_conflict)).assertIsDisplayed()
    }
}

private class FakeChat : GroupChatRepository {
    override val userId = "alice"
    override val workspaceId = "study"
    var createdMembers: List<String> = emptyList()
    private val pending = MutableStateFlow<List<PendingMessage>>(emptyList())
    fun failMessage() { pending.value = listOf(PendingMessage("message", "room", "Hello", ErrorCode.CONFLICT)) }
    override fun observeConversations() = flowOf(ConversationListing(emptyList(), false))
    override fun observeConversation(id: String) = flowOf(Conversation(id, "Study room", listOf("alice", "bob")))
    override fun observeSnapshot(id: String) = flowOf(ChatSnapshot(emptyList(), null))
    override fun observeOutbox(id: String): Flow<List<PendingMessage>> = pending
    override suspend fun createConversation(title: String, members: List<String>, requestId: String): String {
        createdMembers = members
        return "new-room"
    }
    override suspend fun enqueue(roomId: String, text: String) { pending.value = listOf(PendingMessage("message", roomId, text, null)) }
    override suspend fun retry(roomId: String, messageId: String) = Unit
    override suspend fun retryPending() = Unit
    override suspend fun markRead(roomId: String, position: MessagePosition) = Unit
}
