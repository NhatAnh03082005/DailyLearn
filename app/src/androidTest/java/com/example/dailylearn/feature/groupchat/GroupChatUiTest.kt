package com.example.dailylearn.feature.groupchat

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.feature.groupchat.domain.ChatSnapshot
import com.example.dailylearn.feature.groupchat.domain.ChatMessage
import com.example.dailylearn.feature.groupchat.domain.ChatDeck
import com.example.dailylearn.feature.groupchat.domain.ChatCard
import com.example.dailylearn.feature.groupchat.domain.ChatFile
import com.example.dailylearn.feature.groupchat.domain.ChatFileType
import com.example.dailylearn.feature.groupchat.domain.ChatFileRepository
import com.example.dailylearn.feature.groupchat.domain.PendingChatFile
import com.example.dailylearn.feature.groupchat.domain.ShareableDeck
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

    @Test fun previewsDeckBeforeSendingAndImportsReceivedAttachments() {
        val chat = FakeChat()
        val files = FakeFiles()
        val model = ChatRoomViewModel(chat, "room", files)
        compose.setContent { DailyLearnTheme { ChatRoomScreen(model, {}) } }
        compose.onNodeWithText(context.getString(R.string.groupchat_decks)).performClick()
        compose.onNodeWithText("Algebra deck").performClick()
        compose.onNodeWithText("What is 2+2?", substring = true).assertIsDisplayed()
        compose.onAllNodesWithText(context.getString(R.string.groupchat_send)).onLast().performClick()
        compose.waitUntil(5_000) { files.sentDeck == files.deck }

        val file = ChatFile("file-id", "lesson.pdf", ChatFileType.PDF, 8, "a".repeat(64))
        chat.showMessages(listOf(
            ChatMessage("pdf", "bob", "lesson.pdf", MessagePosition(1, "pdf"), file = file),
            ChatMessage("deck", "bob", files.deck.title, MessagePosition(2, "deck"), deck = files.deck),
        ))
        compose.onNodeWithText(context.getString(R.string.groupchat_add_pdf)).performClick()
        compose.waitUntil(5_000) { files.importedPdf == "pdf" }
        compose.onNodeWithText(context.getString(R.string.groupchat_pdf_added)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.groupchat_add_deck)).performClick()
        compose.waitUntil(5_000) { files.importedDeck == "deck" }
        compose.onNodeWithText(context.getString(R.string.groupchat_deck_added)).assertIsDisplayed()
    }
}

private class FakeChat : GroupChatRepository {
    override val userId = "alice"
    override val workspaceId = "study"
    var createdMembers: List<String> = emptyList()
    private val pending = MutableStateFlow<List<PendingMessage>>(emptyList())
    private val snapshot = MutableStateFlow(ChatSnapshot(emptyList(), null))
    fun failMessage() { pending.value = listOf(PendingMessage("message", "room", "Hello", ErrorCode.CONFLICT)) }
    fun showMessages(messages: List<ChatMessage>) { snapshot.value = ChatSnapshot(messages, null) }
    override fun observeConversations() = flowOf(ConversationListing(emptyList(), false))
    override fun observeConversation(id: String) = flowOf(Conversation(id, "Study room", listOf("alice", "bob")))
    override fun observeSnapshot(id: String): Flow<ChatSnapshot> = snapshot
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

private class FakeFiles : ChatFileRepository {
    val deck = ChatDeck("Algebra deck", "Math", listOf(ChatCard("What is 2+2?", "4")))
    var sentDeck: ChatDeck? = null
    var importedPdf: String? = null
    var importedDeck: String? = null
    override fun observePending(roomId: String): Flow<List<PendingChatFile>> = flowOf(emptyList())
    override suspend fun send(roomId: String, contentUri: String) = Unit
    override suspend fun retry(roomId: String, messageId: String) = Unit
    override suspend fun discardPending(roomId: String, messageId: String) = Unit
    override suspend fun importPdf(roomId: String, message: ChatMessage): Boolean { importedPdf = message.id; return false }
    override suspend fun prepareOpen(roomId: String, message: ChatMessage) = error("unused")
    override suspend fun availableDecks() = listOf(ShareableDeck("local", deck.title))
    override suspend fun previewDeck(id: String) = deck
    override suspend fun sendDeck(roomId: String, deck: ChatDeck) { sentDeck = deck }
    override suspend fun importDeck(roomId: String, message: ChatMessage): Boolean { importedDeck = message.id; return false }
}
