package com.example.dailylearn.core.domain.repository

import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.UploadStatus

data class DocumentImportRequest(
    val importId: String,
    val conversationId: String,
    val messageId: String,
    val attachmentId: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
)

/** App-private staging path. Keep it out of network DTOs and logs. */
data class LocalFileRef(val path: String)

data class DocumentImportResult(
    val documentId: String,
    val documentVersion: Int,
    val uploadStatus: UploadStatus,
    val indexStatus: IndexStatus,
    val alreadyImported: Boolean,
)

/** C7 receiver. The chat caller must verify membership and download under Storage Rules first. */
interface AttachmentDocumentImporter {
    suspend fun import(session: StudySession, request: DocumentImportRequest, file: LocalFileRef): DocumentImportResult
}
