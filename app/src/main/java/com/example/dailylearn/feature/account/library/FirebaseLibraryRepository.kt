package com.example.dailylearn.feature.account.library

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.DocumentImportResult
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.feature.account.data.FirestorePaths
import com.example.dailylearn.feature.account.data.LocalTaskState
import com.example.dailylearn.feature.account.data.UploadTaskDao
import com.example.dailylearn.feature.account.data.UploadTaskEntity
import com.example.dailylearn.feature.account.data.int
import com.example.dailylearn.feature.account.data.snapshots
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.account.firebase.awaitWrite
import com.example.dailylearn.feature.account.firebase.toErrorCode
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.FirebaseStorage
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

internal class FirebaseLibraryRepository(
    context: Context,
    private val firestore: FirebaseFirestore,
    private val storage: FirebaseStorage,
    private val uploads: UploadTaskDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : LibraryRepository {
    private val appContext = context.applicationContext
    private val paths = FirestorePaths(firestore)
    private val chatUploads = Mutex()
    private val workManager get() = WorkManager.getInstance(appContext)

    override fun observeFolders(session: StudySession): Flow<List<LibraryFolder>> =
        paths.folders(session.userId, session.workspaceId).snapshots().map { snapshot ->
            snapshot.documents.map {
                LibraryFolder(it.id, it.getString("name").orEmpty(), it.getLong("createdAtMillis") ?: 0L)
            }.sortedBy { it.name.lowercase() }
        }

    override fun observeDocuments(session: StudySession): Flow<List<LibraryDocument>> =
        paths.documents(session.userId, session.workspaceId).snapshots().map { snapshot ->
            snapshot.documents.mapNotNull { it.toLibraryDocument(session.workspaceId) }
        }

    override fun observeVersions(session: StudySession, documentId: String): Flow<List<DocumentVersion>> =
        paths.versions(session.userId, session.workspaceId, documentId).snapshots().map { snapshot ->
            snapshot.documents.mapNotNull { it.toVersion() }.sortedByDescending { it.version }
        }

    override fun observeUploadProgress(session: StudySession): Flow<Map<String, UploadProgress>> =
        workManager.getWorkInfosByTagFlow(UploadWorker.tag(session.userId, session.workspaceId)).map { infos ->
            infos.filter { it.state == WorkInfo.State.RUNNING }.mapNotNull { info ->
                val documentId = info.progress.getString(UploadWorker.KEY_DOCUMENT_ID) ?: return@mapNotNull null
                documentId to UploadProgress(
                    documentId,
                    info.progress.getLong(UploadWorker.KEY_BYTES, 0L),
                    info.progress.getLong(UploadWorker.KEY_TOTAL, 0L),
                )
            }.toMap()
        }

    override fun observeFailedUploads(session: StudySession): Flow<Map<String, String?>> =
        uploads.observe(session.userId, session.workspaceId).map { tasks ->
            tasks.filter { it.state == LocalTaskState.FAILED }.associate { it.documentId to it.failureCode }
        }

    override suspend fun createFolder(session: StudySession, name: String): LibraryFolder {
        val folder = LibraryFolder("folder-" + UUID.randomUUID().toString().take(12), name.trim(), clock())
        paths.folders(session.userId, session.workspaceId).document(folder.folderId)
            .set(mapOf("name" to folder.name, "createdAtMillis" to folder.createdAtMillis)).awaitWrite()
        return folder
    }

    override suspend fun renameFolder(session: StudySession, folderId: String, name: String) {
        paths.folders(session.userId, session.workspaceId).document(folderId).update("name", name.trim()).awaitWrite()
    }

    override suspend fun deleteFolder(session: StudySession, folderId: String) {
        val documents = paths.documents(session.userId, session.workspaceId)
            .whereEqualTo("folderId", folderId).get().await()
        val batch = firestore.batch()
        documents.documents.forEach { batch.update(it.reference, "folderId", null, "updatedAtMillis", clock()) }
        batch.delete(paths.folders(session.userId, session.workspaceId).document(folderId))
        batch.commit().awaitWrite()
    }

    override suspend fun moveDocument(session: StudySession, documentId: String, folderId: String?) {
        paths.document(session.userId, session.workspaceId, documentId)
            .update("folderId", folderId, "updatedAtMillis", clock()).awaitWrite()
    }

    override suspend fun enqueueUpload(
        session: StudySession,
        file: ImportedFile,
        folderId: String?,
        replacing: LibraryDocument?,
        origin: DocumentOrigin,
    ): String {
        val now = clock()
        val fileName = LibraryValidation.safeFileName(file.fileName, file.mimeType)
        val documentId: String
        val version: Int
        if (replacing == null) {
            documentId = "doc-" + UUID.randomUUID().toString()
            version = 1
            paths.document(session.userId, session.workspaceId, documentId).set(
                mapOf(
                    "documentId" to documentId,
                    "workspaceId" to session.workspaceId,
                    "documentVersion" to version,
                    "fileName" to fileName,
                    "mimeType" to file.mimeType,
                    "storagePath" to FirestorePaths.storagePath(
                        session.userId, session.workspaceId, documentId, version, fileName
                    ),
                    "pageCount" to file.pageCount,
                    "uploadStatus" to UploadStatus.QUEUED.name,
                    "indexStatus" to IndexStatus.PENDING.name,
                    "folderId" to folderId,
                    "fileSizeBytes" to file.fileSizeBytes,
                    "origin" to origin.name,
                    "pendingVersion" to null,
                    "deletedAtMillis" to null,
                    "createdAtMillis" to now,
                    "updatedAtMillis" to now,
                )
            ).awaitWrite()
        } else {
            documentId = replacing.documentId
            val reference = paths.document(session.userId, session.workspaceId, documentId)
            val current = reference.get().await()
            val currentVersion = current.int("documentVersion") ?: throw StudyDataException(ErrorCode.NOT_FOUND)
            if (!current.exists() || currentVersion != replacing.metadata.documentVersion ||
                current.int("pendingVersion") != null || current.getLong("deletedAtMillis") != null
            ) {
                throw StudyDataException(ErrorCode.CONFLICT)
            }
            version = currentVersion + 1
            reference.update(
                mapOf(
                    "pendingVersion" to version,
                    "uploadStatus" to UploadStatus.QUEUED.name,
                    "updatedAtMillis" to now,
                )
            ).awaitWrite()
        }
        queueLocalUpload(session, file, documentId, version, fileName, now)
        schedule(session, documentId)
        return documentId
    }

    /** Claims the stable C7 destination and reuses the library's upload worker. */
    suspend fun enqueueChatUpload(
        session: StudySession,
        file: ImportedFile,
        documentId: String,
    ): DocumentImportResult = chatUploads.withLock {
        val now = clock()
        val name = LibraryValidation.safeFileName(file.fileName, file.mimeType)
        val workspace = paths.workspace(session.userId, session.workspaceId)
        val reference = paths.document(session.userId, session.workspaceId, documentId)
        val existing = try {
            withTimeout(10_000) {
                firestore.runTransaction { transaction ->
                    if (!transaction.get(workspace).exists()) {
                        throw FirebaseFirestoreException("Workspace unavailable", FirebaseFirestoreException.Code.PERMISSION_DENIED)
                    }
                    val document = transaction.get(reference)
                    if (!document.exists()) {
                        transaction.set(reference, mapOf(
                            "documentId" to documentId,
                            "workspaceId" to session.workspaceId,
                            "documentVersion" to 1,
                            "fileName" to name,
                            "mimeType" to file.mimeType,
                            "storagePath" to FirestorePaths.storagePath(
                                session.userId, session.workspaceId, documentId, 1, name,
                            ),
                            "pageCount" to file.pageCount,
                            "fileSizeBytes" to file.fileSizeBytes,
                            "uploadStatus" to UploadStatus.QUEUED.name,
                            "indexStatus" to IndexStatus.PENDING.name,
                            "origin" to DocumentOrigin.CHAT.name,
                            "createdAtMillis" to now,
                            "updatedAtMillis" to now,
                        ))
                        null
                    } else {
                        val previous = document.toLibraryDocument(session.workspaceId) ?: throw FirebaseFirestoreException(
                            "Invalid document metadata", FirebaseFirestoreException.Code.INVALID_ARGUMENT,
                        )
                        if (previous.origin != DocumentOrigin.CHAT || previous.isDeleted) {
                            throw FirebaseFirestoreException("Document unavailable", FirebaseFirestoreException.Code.NOT_FOUND)
                        }
                        previous
                    }
                }.await()
            }
        } catch (_: TimeoutCancellationException) {
            // The stable ID allows retry if acknowledgement was lost after commit.
            throw StudyDataException(ErrorCode.OFFLINE)
        }
        val metadata = existing?.metadata
        val status = metadata?.uploadStatus ?: UploadStatus.QUEUED
        if (status == UploadStatus.QUEUED && (metadata?.documentVersion ?: 1) == 1) {
            if (existing != null && (existing.metadata.fileName != name || existing.fileSizeBytes != file.fileSizeBytes
                    || existing.metadata.pageCount != file.pageCount)) {
                throw StudyDataException(ErrorCode.INVALID_INPUT)
            }
            val localTask = uploads.find(documentId)
            if (localTask == null || !File(localTask.localPath).exists()) {
                queueLocalUpload(session, file, documentId, 1, name, now)
            }
            schedule(session, documentId, ExistingWorkPolicy.KEEP)
        }
        DocumentImportResult(
            documentId, metadata?.documentVersion ?: 1, status, metadata?.indexStatus ?: IndexStatus.PENDING,
            alreadyImported = existing != null,
        )
    }

    private suspend fun queueLocalUpload(
        session: StudySession,
        file: ImportedFile,
        documentId: String,
        version: Int,
        fileName: String,
        now: Long,
    ) {
        val queued = File(File(appContext.filesDir, UPLOAD_DIRECTORY).apply { mkdirs() }, "$documentId-v$version")
        if (!file.file.renameTo(queued)) {
            file.file.copyTo(queued, overwrite = true)
            file.file.delete()
        }
        uploads.save(
            UploadTaskEntity(
                documentId = documentId,
                userId = session.userId,
                workspaceId = session.workspaceId,
                documentVersion = version,
                localPath = queued.absolutePath,
                fileName = fileName,
                mimeType = file.mimeType,
                pageCount = file.pageCount,
                fileSizeBytes = file.fileSizeBytes,
                ocrPages = file.ocrPages,
                state = LocalTaskState.QUEUED,
                createdAtMillis = now,
            )
        )
    }

    override suspend fun retryUpload(session: StudySession, documentId: String) {
        val task = uploads.find(documentId)
        if (task == null || task.userId != session.userId || task.workspaceId != session.workspaceId ||
            !File(task.localPath).exists()
        ) {
            throw StudyDataException(ErrorCode.NOT_FOUND)
        }
        uploads.setState(documentId, LocalTaskState.QUEUED)
        paths.document(session.userId, session.workspaceId, documentId)
            .update("uploadStatus", UploadStatus.QUEUED.name, "updatedAtMillis", clock()).awaitWrite()
        schedule(session, documentId)
    }

    override suspend fun moveToTrash(session: StudySession, documentId: String) {
        paths.document(session.userId, session.workspaceId, documentId)
            .update("deletedAtMillis", clock(), "updatedAtMillis", clock()).awaitWrite()
    }

    override suspend fun restore(session: StudySession, documentId: String) {
        paths.document(session.userId, session.workspaceId, documentId)
            .update("deletedAtMillis", null, "updatedAtMillis", clock()).awaitWrite()
    }

    override suspend fun deletePermanently(session: StudySession, documentId: String) {
        workManager.cancelUniqueWork(UploadWorker.workName(documentId))
        uploads.find(documentId)?.let { File(it.localPath).delete() }
        uploads.delete(documentId)
        val document = paths.document(session.userId, session.workspaceId, documentId)
        val versions = paths.versions(session.userId, session.workspaceId, documentId).get().await()
        val storagePaths = versions.documents.mapNotNull { it.getString("storagePath") }.toMutableSet()
        document.get().await().getString("storagePath")?.let(storagePaths::add)
        storagePaths.forEach { path ->
            try {
                storage.reference.child(path).delete().await()
            } catch (failure: Exception) {
                if (failure.toErrorCode() != ErrorCode.NOT_FOUND) throw failure
            }
        }
        val batch = firestore.batch()
        versions.documents.forEach { batch.delete(it.reference) }
        batch.delete(paths.readingState(session.userId, session.workspaceId, documentId))
        batch.delete(document)
        batch.commit().awaitWrite()
    }

    override suspend fun version(session: StudySession, documentId: String, version: Int): DocumentVersion? =
        paths.versions(session.userId, session.workspaceId, documentId).document(version.toString())
            .get().await().toVersion()

    override suspend fun download(storagePath: String, destination: File) {
        storage.reference.child(storagePath).getFile(destination).await()
    }

    private fun schedule(session: StudySession, documentId: String, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        val request = OneTimeWorkRequestBuilder<UploadWorker>()
            .setInputData(workDataOf(UploadWorker.KEY_DOCUMENT_ID to documentId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(UploadWorker.tag(session.userId, session.workspaceId))
            .build()
        workManager.enqueueUniqueWork(UploadWorker.workName(documentId), policy, request)
    }

    companion object {
        const val UPLOAD_DIRECTORY = "pending-uploads"
    }
}

internal fun DocumentSnapshot.toLibraryDocument(workspaceId: String): LibraryDocument? {
    val version = int("documentVersion") ?: return null
    return LibraryDocument(
        metadata = DocumentMetadata(
            documentId = id,
            workspaceId = workspaceId,
            documentVersion = version,
            fileName = getString("fileName").orEmpty(),
            mimeType = getString("mimeType") ?: LibraryValidation.MIME_PDF,
            storagePath = getString("storagePath").orEmpty(),
            pageCount = int("pageCount") ?: 0,
            uploadStatus = enumOrDefault(getString("uploadStatus"), UploadStatus.FAILED),
            indexStatus = enumOrDefault(getString("indexStatus"), IndexStatus.PENDING),
        ),
        folderId = getString("folderId"),
        fileSizeBytes = getLong("fileSizeBytes") ?: 0L,
        createdAtMillis = getLong("createdAtMillis") ?: 0L,
        updatedAtMillis = getLong("updatedAtMillis") ?: 0L,
        deletedAtMillis = getLong("deletedAtMillis"),
        pendingVersion = int("pendingVersion"),
        origin = enumOrDefault(getString("origin"), DocumentOrigin.UPLOAD),
    )
}

internal fun DocumentSnapshot.toVersion(): DocumentVersion? {
    if (!exists()) return null
    @Suppress("UNCHECKED_CAST")
    val pages = (get("ocrPages") as? List<Any?>)?.map { it?.toString().orEmpty() }.orEmpty()
    return DocumentVersion(
        version = int("version") ?: return null,
        fileName = getString("fileName").orEmpty(),
        mimeType = getString("mimeType") ?: LibraryValidation.MIME_PDF,
        storagePath = getString("storagePath") ?: return null,
        fileSizeBytes = getLong("fileSizeBytes") ?: 0L,
        pageCount = int("pageCount") ?: 0,
        uploadedAtMillis = getLong("uploadedAtMillis") ?: 0L,
        ocrPages = pages,
    )
}

private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: fallback
