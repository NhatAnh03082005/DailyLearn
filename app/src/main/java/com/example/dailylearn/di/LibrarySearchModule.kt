package com.example.dailylearn.di

import android.content.Context
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.library.LibraryRepository
import com.example.dailylearn.feature.account.library.data.LibrarySearchAdapter
import com.example.dailylearn.feature.account.library.data.PrivateDocumentHttp
import com.example.dailylearn.feature.account.library.data.PrivateLibraryIndexAdapter
import com.example.dailylearn.feature.account.library.data.SavedPageIndex
import com.example.dailylearn.feature.account.library.data.SavedPageSearchDatabase
import com.example.dailylearn.feature.account.library.domain.PrivateLibrarySearch
import com.example.dailylearn.feature.account.library.domain.PrivateLibraryIndex
import com.example.dailylearn.feature.account.offline.OfflineStore

internal fun providePrivateLibrarySearch(
    context: Context,
    session: StudySession,
    library: LibraryRepository,
    offline: OfflineStore,
    baseUrl: String?,
    allowEmulatorHttp: Boolean,
    token: suspend () -> String?,
    checkSession: () -> Unit,
): PrivateLibrarySearch = LibrarySearchAdapter(session, library,
    SavedPageIndex(SavedPageSearchDatabase.get(context), offline, session),
    baseUrl, allowEmulatorHttp, token, checkSession)

internal fun providePrivateLibraryIndex(
    session: StudySession,
    baseUrl: String,
    allowEmulatorHttp: Boolean,
    token: suspend () -> String?,
    checkSession: () -> Unit,
): PrivateLibraryIndex = PrivateLibraryIndexAdapter(
    session.workspaceId, PrivateDocumentHttp(baseUrl, allowEmulatorHttp, token, checkSession),
)
