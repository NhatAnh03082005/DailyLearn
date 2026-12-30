package com.example.dailylearn.di

import android.content.Context
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.groupchat.data.ChatOutboxDatabase
import com.example.dailylearn.feature.groupchat.data.FirestoreGroupChat
import com.example.dailylearn.feature.groupchat.domain.GroupChatRepository

internal object GroupChatModule {
    fun create(context: Context, userId: String, workspaceId: String): GroupChatRepository = FirestoreGroupChat(
        userId, workspaceId, FirebaseEnvironment.auth(context), FirebaseEnvironment.firestore(context),
        ChatOutboxDatabase.get(context).outbox(),
    )
}
