package com.example.dailylearn.feature.account.library

import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.feature.account.data.NameError
import java.io.File
import kotlinx.coroutines.flow.Flow

internal enum class DocumentOrigin { UPLOAD, SCAN, CHAT }

internal data class LibraryFolder(val folderId: String, val name: String, val createdAtMillis: Long)

internal data class LibraryDocument(
    val metadata: DocumentMetadata,
    val folderId: String?,
    val fileSizeBytes: Long,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val deletedAtMillis: Long?,
    /** Version being uploaded to replace [DocumentMetadata.documentVersion], or null when nothing is pending. */
    val pendingVersion: Int?,
    val origin: DocumentOrigin,
) {
    val documentId: String get() = metadata.documentId
    val isDeleted: Boolean get() = deletedAtMillis != null

    /** A new document can be read after its first upload; during a replacement the current version stays readable. */
    val isReadable: Boolean get() = metadata.uploadStatus == UploadStatus.UPLOADED || pendingVersion != null
}

internal data class DocumentVersion(
    val version: Int,
    val fileName: String,
    val mimeType: String,
    val storagePath: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val uploadedAtMillis: Long,
    val ocrPages: List<String>,
)

/** A file already copied into app storage and checked, ready to be queued for upload. */
internal data class ImportedFile(
    val file: File,
    val fileName: String,
    val mimeType: String,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val ocrPages: List<String> = emptyList(),
)

/** Upload progress reported by WorkManager for one document. */
internal data class UploadProgress(val documentId: String, val bytesTransferred: Long, val totalBytes: Long) {
    val fraction: Float get() = if (totalBytes <= 0) 0f else (bytesTransferred.toFloat() / totalBytes).coerceIn(0f, 1f)
}

/** F04 boundary: folders, documents, versions and the trash for the session's workspace. */
internal interface LibraryRepository {
    fun observeFolders(session: StudySession): Flow<List<LibraryFolder>>

    fun observeDocuments(session: StudySession): Flow<List<LibraryDocument>>

    fun observeVersions(session: StudySession, documentId: String): Flow<List<DocumentVersion>>

    fun observeUploadProgress(session: StudySession): Flow<Map<String, UploadProgress>>

    /** Documents whose upload failed on this device and can be retried with the local copy. */
    fun observeFailedUploads(session: StudySession): Flow<Map<String, String?>>

    suspend fun createFolder(session: StudySession, name: String): LibraryFolder

    suspend fun renameFolder(session: StudySession, folderId: String, name: String)

    /** Deletes the folder and moves its documents to the library root. */
    suspend fun deleteFolder(session: StudySession, folderId: String)

    suspend fun moveDocument(session: StudySession, documentId: String, folderId: String?)

    /** Queues [file] as a new document, or as the next version of [replacing]. Returns the document ID. */
    suspend fun enqueueUpload(
        session: StudySession,
        file: ImportedFile,
        folderId: String?,
        replacing: LibraryDocument? = null,
        origin: DocumentOrigin = DocumentOrigin.UPLOAD,
    ): String

    suspend fun retryUpload(session: StudySession, documentId: String)

    suspend fun moveToTrash(session: StudySession, documentId: String)

    suspend fun restore(session: StudySession, documentId: String)

    suspend fun deletePermanently(session: StudySession, documentId: String)

    suspend fun version(session: StudySession, documentId: String, version: Int): DocumentVersion?

    suspend fun download(storagePath: String, destination: File)
}

internal object LibraryValidation {
    const val MAX_FOLDER_NAME_LENGTH = 40
    const val MAX_PDF_BYTES = 10L * 1024 * 1024
    const val MAX_TEXT_BYTES = 1L * 1024 * 1024
    const val MAX_PAGES = 100
    const val MAX_FILE_NAME_LENGTH = 120

    fun folderName(name: String, existing: List<LibraryFolder>, ignoreId: String? = null): NameError? =
        NameError.check(name, MAX_FOLDER_NAME_LENGTH, existing.filter { it.folderId != ignoreId }.map { it.name })

    /** Keeps the name readable while making it safe as the last segment of a Storage path. */
    fun safeFileName(name: String, mimeType: String): String {
        val extension = if (mimeType == MIME_TEXT) ".txt" else ".pdf"
        val base = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[\\u0000-\\u001f#\\[\\]*?:\"<>|]"), "_")
            .trim().trim('.')
            .ifEmpty { "document$extension" }
        val withExtension = if (base.endsWith(extension, ignoreCase = true)) base else base + extension
        if (withExtension.length <= MAX_FILE_NAME_LENGTH) return withExtension
        return withExtension.take(MAX_FILE_NAME_LENGTH - extension.length) + extension
    }

    const val MIME_PDF = "application/pdf"
    const val MIME_TEXT = "text/plain"
}

/** Filters the library list the way the screen shows it. */
internal fun List<LibraryDocument>.visibleIn(filter: LibraryFilter): List<LibraryDocument> = when (filter) {
    LibraryFilter.All -> filterNot { it.isDeleted }
    LibraryFilter.Unfiled -> filter { !it.isDeleted && it.folderId == null }
    LibraryFilter.Trash -> filter { it.isDeleted }
    is LibraryFilter.Folder -> filter { !it.isDeleted && it.folderId == filter.folderId }
}.sortedByDescending { it.updatedAtMillis }

internal sealed interface LibraryFilter {
    data object All : LibraryFilter
    data object Unfiled : LibraryFilter
    data object Trash : LibraryFilter
    data class Folder(val folderId: String) : LibraryFilter
}
