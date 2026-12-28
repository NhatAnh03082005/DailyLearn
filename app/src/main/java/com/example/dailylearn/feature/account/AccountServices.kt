package com.example.dailylearn.feature.account

import android.content.Context
import com.example.dailylearn.core.domain.repository.AttachmentDocumentImporter
import com.example.dailylearn.di.ChatPdfImportModule
import com.example.dailylearn.feature.account.auth.AuthRepository
import com.example.dailylearn.feature.account.auth.FirebaseAuthRepository
import com.example.dailylearn.feature.account.data.AccountDatabase
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.library.FirebaseLibraryRepository
import com.example.dailylearn.feature.account.library.LibraryRepository
import com.example.dailylearn.feature.account.offline.OfflineRepository
import com.example.dailylearn.feature.account.profile.FirestoreProfileRepository
import com.example.dailylearn.feature.account.profile.ProfileRepository
import com.example.dailylearn.feature.account.reader.ReaderStore
import com.example.dailylearn.feature.account.data.FirestorePaths

/** Composition root for F01–F05. Screens and workers obtain the Firebase-backed implementations from here. */
internal class AccountServices private constructor(context: Context) {
    private val appContext = context.applicationContext
    val firebaseAuth = FirebaseEnvironment.auth(appContext)
    val firestore = FirebaseEnvironment.firestore(appContext)
    val storage = FirebaseEnvironment.storage(appContext)
    val database = AccountDatabase.get(appContext)
    val paths = FirestorePaths(firestore)

    val auth: AuthRepository = FirebaseAuthRepository(firebaseAuth)
    val profiles: ProfileRepository = FirestoreProfileRepository(paths)
    private val libraryBackend = FirebaseLibraryRepository(appContext, firestore, storage, database.uploads())
    val library: LibraryRepository = libraryBackend
    val attachmentDocuments: AttachmentDocumentImporter = ChatPdfImportModule.create(
        appContext, { firebaseAuth.currentUser?.takeUnless { it.isAnonymous }?.uid }, libraryBackend,
    )
    val reader = ReaderStore(appContext, database.reader(), paths)
    val offline = OfflineRepository(appContext, database.offline())

    companion object {
        @Volatile
        private var instance: AccountServices? = null

        fun get(context: Context): AccountServices = instance ?: synchronized(this) {
            instance ?: AccountServices(context).also { instance = it }
        }
    }
}
