package com.example.dailylearn.feature.account.library

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.data.FirestorePaths
import com.example.dailylearn.feature.account.data.LocalTaskState
import com.example.dailylearn.feature.account.data.UploadTaskEntity
import com.example.dailylearn.feature.account.data.int
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.account.firebase.awaitWrite
import com.example.dailylearn.feature.account.firebase.toErrorCode
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.StorageMetadata
import java.io.File
import kotlinx.coroutines.CancellationException

/**
 * Uploads one queued document version to Cloud Storage, records the version and then publishes it in the
 * library. The task survives process death; it is checked against the signed-in account before sending.
 */
internal class UploadWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val documentId = inputData.getString(KEY_DOCUMENT_ID) ?: return Result.failure()
        val services = AccountServices.get(applicationContext)
        val tasks = services.database.uploads()
        val task = tasks.find(documentId) ?: return Result.success()
        if (services.firebaseAuth.currentUser?.uid != task.userId) {
            tasks.setState(documentId, LocalTaskState.FAILED, ErrorCode.UNAUTHENTICATED.name)
            return Result.failure()
        }
        val file = File(task.localPath)
        if (!file.exists()) {
            tasks.setState(documentId, LocalTaskState.FAILED, ErrorCode.NOT_FOUND.name)
            return Result.failure()
        }
        val document = services.paths.document(task.userId, task.workspaceId, documentId)
        tasks.setState(documentId, LocalTaskState.RUNNING)
        return try {
            document.update("uploadStatus", UploadStatus.UPLOADING.name).awaitWrite()
            upload(services, task, file)
            tasks.delete(documentId)
            file.delete()
            Result.success()
        } catch (canceled: CancellationException) {
            tasks.setState(documentId, LocalTaskState.QUEUED)
            throw canceled
        } catch (failure: Exception) {
            val code = failure.toErrorCode()
            val transient = code == ErrorCode.OFFLINE || code == ErrorCode.UNAVAILABLE
            if (transient && runAttemptCount < MAX_ATTEMPTS) {
                tasks.setState(documentId, LocalTaskState.QUEUED)
                runCatching { document.update("uploadStatus", UploadStatus.QUEUED.name).awaitWrite() }
                Result.retry()
            } else {
                tasks.setState(documentId, LocalTaskState.FAILED, code.name)
                runCatching { document.update("uploadStatus", UploadStatus.FAILED.name).awaitWrite() }
                Result.failure()
            }
        }
    }

    private suspend fun upload(services: AccountServices, task: UploadTaskEntity, file: File) {
        val storagePath = FirestorePaths.storagePath(
            task.userId, task.workspaceId, task.documentId, task.documentVersion, task.fileName
        )
        val metadata = StorageMetadata.Builder()
            .setContentType(task.mimeType)
            .setCustomMetadata("documentId", task.documentId)
            .setCustomMetadata("documentVersion", task.documentVersion.toString())
            .build()
        val upload = services.storage.reference.child(storagePath).putFile(Uri.fromFile(file), metadata)
        upload.addOnProgressListener { snapshot ->
            setProgressAsync(
                workDataOf(
                    KEY_DOCUMENT_ID to task.documentId,
                    KEY_BYTES to snapshot.bytesTransferred,
                    KEY_TOTAL to snapshot.totalByteCount,
                )
            )
        }
        upload.await()

        val now = System.currentTimeMillis()
        services.paths.versions(task.userId, task.workspaceId, task.documentId)
            .document(task.documentVersion.toString())
            .set(
                mapOf(
                    "version" to task.documentVersion,
                    "fileName" to task.fileName,
                    "mimeType" to task.mimeType,
                    "storagePath" to storagePath,
                    "fileSizeBytes" to task.fileSizeBytes,
                    "pageCount" to task.pageCount,
                    "uploadedAtMillis" to now,
                    "ocrPages" to task.ocrPages,
                )
            ).await()

        val reference = services.paths.document(task.userId, task.workspaceId, task.documentId)
        services.firestore.runTransaction { transaction ->
            val snapshot = transaction.get(reference)
            if (!snapshot.exists()) {
                throw FirebaseFirestoreException("Document removed", FirebaseFirestoreException.Code.NOT_FOUND)
            }
            val pending = snapshot.int("pendingVersion")
            val current = snapshot.int("documentVersion")
            val expected = if (pending != null) pending == task.documentVersion else current == task.documentVersion
            if (!expected) {
                throw FirebaseFirestoreException("Version changed", FirebaseFirestoreException.Code.ABORTED)
            }
            transaction.update(
                reference,
                mapOf(
                    "documentVersion" to task.documentVersion,
                    "fileName" to task.fileName,
                    "mimeType" to task.mimeType,
                    "storagePath" to storagePath,
                    "pageCount" to task.pageCount,
                    "fileSizeBytes" to task.fileSizeBytes,
                    "uploadStatus" to UploadStatus.UPLOADED.name,
                    // F06 indexes each new version on the backend.
                    "indexStatus" to IndexStatus.PENDING.name,
                    "pendingVersion" to null,
                    "updatedAtMillis" to now,
                )
            )
            null
        }.await()
    }

    companion object {
        const val KEY_DOCUMENT_ID = "documentId"
        const val KEY_BYTES = "bytesTransferred"
        const val KEY_TOTAL = "totalBytes"
        private const val MAX_ATTEMPTS = 5

        fun workName(documentId: String) = "upload-$documentId"

        fun tag(userId: String, workspaceId: String) = "upload:$userId/$workspaceId"
    }
}
