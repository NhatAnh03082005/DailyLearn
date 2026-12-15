package com.example.dailylearn.feature.account.offline

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.data.OfflineDocumentDao
import com.example.dailylearn.feature.account.data.OfflineDocumentEntity
import com.example.dailylearn.feature.account.data.OfflineStatus
import com.example.dailylearn.feature.account.firebase.toErrorCode
import com.example.dailylearn.feature.account.library.LibraryValidation
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

/** Offline copies of library documents (F02, screen “Offline downloads”). */
internal interface OfflineStore {
    fun observeAll(userId: String): Flow<List<OfflineDocumentEntity>>

    suspend fun readyFile(session: StudySession, documentId: String, documentVersion: Int): File?

    suspend fun find(session: StudySession, documentId: String): OfflineDocumentEntity?

    suspend fun download(session: StudySession, document: DocumentMetadata)

    suspend fun retry(entry: OfflineDocumentEntity)

    suspend fun remove(entry: OfflineDocumentEntity)

    suspend fun removeDocument(session: StudySession, documentId: String)
}

internal class OfflineRepository(
    context: Context,
    private val dao: OfflineDocumentDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : OfflineStore {
    private val appContext = context.applicationContext
    private val workManager get() = WorkManager.getInstance(appContext)

    override fun observeAll(userId: String): Flow<List<OfflineDocumentEntity>> = dao.observeAll(userId)

    override suspend fun find(session: StudySession, documentId: String): OfflineDocumentEntity? =
        dao.find(session.userId, session.workspaceId, documentId)

    /** Returns the downloaded file for exactly this version, or null when it is missing or still downloading. */
    override suspend fun readyFile(session: StudySession, documentId: String, documentVersion: Int): File? {
        val entry = dao.find(session.userId, session.workspaceId, documentId) ?: return null
        val file = File(entry.localPath)
        return file.takeIf {
            entry.status == OfflineStatus.READY && entry.documentVersion == documentVersion && it.exists()
        }
    }

    override suspend fun download(session: StudySession, document: DocumentMetadata) {
        val extension = if (document.mimeType == LibraryValidation.MIME_TEXT) "txt" else "pdf"
        val directory = File(appContext.filesDir, "offline/${session.userId}/${session.workspaceId}").apply { mkdirs() }
        val previous = dao.find(session.userId, session.workspaceId, document.documentId)
        dao.save(
            OfflineDocumentEntity(
                userId = session.userId,
                workspaceId = session.workspaceId,
                workspaceName = session.workspaceName,
                documentId = document.documentId,
                documentVersion = document.documentVersion,
                fileName = document.fileName,
                mimeType = document.mimeType,
                storagePath = document.storagePath,
                pageCount = document.pageCount,
                localPath = File(directory, "${document.documentId}-v${document.documentVersion}.$extension").absolutePath,
                fileSizeBytes = previous?.fileSizeBytes ?: 0L,
                status = OfflineStatus.DOWNLOADING,
                updatedAtMillis = clock(),
            )
        )
        previous?.takeIf { it.documentVersion != document.documentVersion }?.let { File(it.localPath).delete() }
        enqueue(session.userId, session.workspaceId, document.documentId)
    }

    override suspend fun retry(entry: OfflineDocumentEntity) {
        dao.setStatus(
            entry.userId, entry.workspaceId, entry.documentId, entry.documentVersion,
            OfflineStatus.DOWNLOADING, null, entry.fileSizeBytes, clock(),
        )
        enqueue(entry.userId, entry.workspaceId, entry.documentId)
    }

    override suspend fun remove(entry: OfflineDocumentEntity) {
        workManager.cancelUniqueWork(workName(entry.userId, entry.workspaceId, entry.documentId))
        File(entry.localPath).delete()
        dao.delete(entry.userId, entry.workspaceId, entry.documentId)
    }

    override suspend fun removeDocument(session: StudySession, documentId: String) {
        dao.find(session.userId, session.workspaceId, documentId)?.let { remove(it) }
    }

    private fun enqueue(userId: String, workspaceId: String, documentId: String) {
        val request = OneTimeWorkRequestBuilder<OfflineDownloadWorker>()
            .setInputData(
                workDataOf(
                    OfflineDownloadWorker.KEY_USER_ID to userId,
                    OfflineDownloadWorker.KEY_WORKSPACE_ID to workspaceId,
                    OfflineDownloadWorker.KEY_DOCUMENT_ID to documentId,
                )
            )
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(workName(userId, workspaceId, documentId), ExistingWorkPolicy.REPLACE, request)
    }

    companion object {
        fun workName(userId: String, workspaceId: String, documentId: String) = "offline-$userId-$workspaceId-$documentId"
    }
}

internal class OfflineDownloadWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val userId = inputData.getString(KEY_USER_ID) ?: return Result.failure()
        val workspaceId = inputData.getString(KEY_WORKSPACE_ID) ?: return Result.failure()
        val documentId = inputData.getString(KEY_DOCUMENT_ID) ?: return Result.failure()
        val services = AccountServices.get(applicationContext)
        val dao = services.database.offline()
        val entry = dao.find(userId, workspaceId, documentId) ?: return Result.success()
        if (services.firebaseAuth.currentUser?.uid != userId) {
            mark(entry, OfflineStatus.FAILED, ErrorCode.UNAUTHENTICATED, 0L)
            return Result.failure()
        }
        val destination = File(entry.localPath)
        val partial = File(destination.parentFile, destination.name + ".part")
        return try {
            destination.parentFile?.mkdirs()
            services.library.download(entry.storagePath, partial)
            destination.delete()
            if (!partial.renameTo(destination)) {
                partial.copyTo(destination, overwrite = true)
                partial.delete()
            }
            mark(entry, OfflineStatus.READY, null, destination.length())
            Result.success()
        } catch (canceled: CancellationException) {
            partial.delete()
            throw canceled
        } catch (failure: Exception) {
            partial.delete()
            val code = failure.toErrorCode()
            if (code == ErrorCode.OFFLINE && runAttemptCount < 5) {
                Result.retry()
            } else {
                mark(entry, OfflineStatus.FAILED, code, 0L)
                Result.failure()
            }
        }
    }

    private suspend fun mark(entry: OfflineDocumentEntity, status: OfflineStatus, code: ErrorCode?, size: Long) {
        AccountServices.get(applicationContext).database.offline().setStatus(
            entry.userId, entry.workspaceId, entry.documentId, entry.documentVersion,
            status, code?.name, size, System.currentTimeMillis(),
        )
    }

    companion object {
        const val KEY_USER_ID = "userId"
        const val KEY_WORKSPACE_ID = "workspaceId"
        const val KEY_DOCUMENT_ID = "documentId"
    }
}
