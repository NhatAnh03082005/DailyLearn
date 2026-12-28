package com.example.dailylearn.di

import android.content.Context
import com.example.dailylearn.core.domain.repository.AttachmentDocumentImporter
import com.example.dailylearn.feature.account.library.DocumentImporter
import com.example.dailylearn.feature.account.library.FirebaseLibraryRepository
import com.example.dailylearn.feature.account.library.data.ChatAttachmentImportAdapter
import java.io.File

internal object ChatPdfImportModule {
    fun create(
        context: Context,
        currentUserId: () -> String?,
        library: FirebaseLibraryRepository,
    ): AttachmentDocumentImporter = ChatAttachmentImportAdapter(
        File(context.cacheDir, "chat-attachments"),
        currentUserId,
        DocumentImporter(context),
        library,
    )
}
