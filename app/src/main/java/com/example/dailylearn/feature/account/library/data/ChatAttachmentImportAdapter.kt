package com.example.dailylearn.feature.account.library.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.AttachmentDocumentImporter
import com.example.dailylearn.core.domain.repository.DocumentImportRequest
import com.example.dailylearn.core.domain.repository.DocumentImportResult
import com.example.dailylearn.core.domain.repository.LocalFileRef
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.firebase.toErrorCode
import com.example.dailylearn.feature.account.library.DocumentImporter
import com.example.dailylearn.feature.account.library.FirebaseLibraryRepository
import com.example.dailylearn.feature.account.library.LibraryValidation
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class ChatAttachmentImportAdapter(
    private val attachmentDirectory: File,
    private val currentUserId: () -> String?,
    private val importer: DocumentImporter,
    private val library: FirebaseLibraryRepository,
) : AttachmentDocumentImporter {
    override suspend fun import(
        session: StudySession,
        request: DocumentImportRequest,
        file: LocalFileRef,
    ): DocumentImportResult = withContext(Dispatchers.IO) {
        val userId = currentUserId() ?: throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        if (userId != session.userId) throw StudyDataException(ErrorCode.FORBIDDEN)
        val parts = listOf(userId, session.workspaceId, request.conversationId, request.messageId, request.attachmentId)
        if (parts.any { !validId(it) } || request.importId.isBlank() || request.fileName.isBlank()
            || request.mimeType != LibraryValidation.MIME_PDF || request.sizeBytes !in 1..LibraryValidation.MAX_PDF_BYTES) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }

        try {
            val source = File(file.path).canonicalFile
            if (source.parentFile != attachmentDirectory.canonicalFile) throw StudyDataException(ErrorCode.FORBIDDEN)
            if (!source.isFile) throw StudyDataException(ErrorCode.NOT_FOUND)
            if (source.length() != request.sizeBytes) throw StudyDataException(ErrorCode.INVALID_INPUT)
            val staged = importer.importLocal(source, request.fileName, emptyList())
            try {
                if (staged.fileSizeBytes != request.sizeBytes) throw StudyDataException(ErrorCode.INVALID_INPUT)
                if (currentUserId() != userId) throw StudyDataException(ErrorCode.UNAUTHENTICATED)
                val identity = parts.joinToString("\u0000").toByteArray(Charsets.UTF_8)
                val digest = MessageDigest.getInstance("SHA-256").digest(identity)
                val documentId = "chat-" + digest.joinToString("") { "%02x".format(it) }
                library.enqueueChatUpload(session, staged, documentId)
            } finally {
                staged.file.delete()
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: StudyDataException) {
            throw failure
        } catch (failure: Exception) {
            throw StudyDataException(failure.toErrorCode())
        }
    }

    private fun validId(value: String): Boolean =
        value.length in 1..128 && value.isNotBlank() && value != "." && value != ".." &&
            value.none { it == '/' || it.code < 32 }
}
