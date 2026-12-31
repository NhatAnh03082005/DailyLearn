package com.example.dailylearn.di

import android.content.Context
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.groupchat.data.ChatOutboxDatabase
import com.example.dailylearn.feature.groupchat.data.ChatFileOutboxDatabase
import com.example.dailylearn.feature.groupchat.data.FirebaseChatFiles
import com.example.dailylearn.feature.groupchat.data.FirestoreGroupChat
import com.example.dailylearn.feature.groupchat.domain.GroupChatRepository
import com.example.dailylearn.feature.groupchat.domain.ChatFileRepository
import com.example.dailylearn.feature.groupchat.domain.ChatDeckAccess
import com.example.dailylearn.feature.groupchat.domain.ChatDeck
import com.example.dailylearn.feature.groupchat.domain.ChatCard
import com.example.dailylearn.feature.groupchat.domain.ShareableDeck
import com.example.dailylearn.feature.flashcard.data.deckStore
import com.example.dailylearn.feature.flashcard.domain.DeckImportRequest
import com.example.dailylearn.feature.flashcard.domain.DeckImportSource
import com.example.dailylearn.feature.flashcard.domain.SharedCard

internal object GroupChatModule {
    fun create(context: Context, userId: String, workspaceId: String): GroupChatRepository = FirestoreGroupChat(
        userId, workspaceId, FirebaseEnvironment.auth(context), FirebaseEnvironment.firestore(context),
        ChatOutboxDatabase.get(context).outbox(),
    )

    fun files(context: Context, session: StudySession, chat: GroupChatRepository): ChatFileRepository = FirebaseChatFiles(
        context, session, FirebaseEnvironment.auth(context), FirebaseEnvironment.firestore(context),
        FirebaseEnvironment.storage(context), chat as FirestoreGroupChat, ChatFileOutboxDatabase.get(context).outbox(),
        AccountServices.get(context).attachmentDocuments, deckAccess(context, session),
    )

    private fun deckAccess(context: Context, session: StudySession): ChatDeckAccess {
        val store = deckStore(context)
        return object : ChatDeckAccess {
            override suspend fun list() = store.decks(session).filter { it.cards.isNotEmpty() }
                .map { ShareableDeck(it.id, it.title) }
            override suspend fun read(id: String): ChatDeck = store.read(session, id).let { content ->
                ChatDeck(content.title, content.topic, content.cards.map { ChatCard(it.question, it.answer) })
            }
            override suspend fun import(importId: String, deck: ChatDeck): Boolean = store.import(session,
                DeckImportRequest(importId, DeckImportSource.CHAT, deck.title, deck.topic,
                    deck.cards.map { SharedCard(it.question, it.answer) })).alreadyImported
        }
    }
}
