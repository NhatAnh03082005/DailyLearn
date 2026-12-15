package com.example.dailylearn.feature.account.firebase

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.StorageException
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout

private val directExecutor = Executor { it.run() }

internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener(directExecutor) { task ->
        val failure = task.exception
        when {
            failure != null -> continuation.resumeWithException(failure)
            task.isCanceled -> continuation.cancel()
            else -> {
                @Suppress("UNCHECKED_CAST")
                continuation.resume(task.result as T)
            }
        }
    }
}

/**
 * Firestore applies writes to its local cache immediately and only completes the task when the server confirms.
 * Offline, the write stays queued and is sent after reconnecting, so the caller continues after a short wait.
 */
internal suspend fun Task<Void>.awaitWrite(timeoutMillis: Long = 4_000) {
    try {
        withTimeout(timeoutMillis) { await() }
    } catch (_: TimeoutCancellationException) {
        // Queued in the local cache; Firestore will retry when the device is online.
    }
}

internal fun Throwable.toErrorCode(): ErrorCode = when (this) {
    is StudyDataException -> code
    is FirebaseNetworkException -> ErrorCode.OFFLINE
    is FirebaseFirestoreException -> when (code) {
        FirebaseFirestoreException.Code.UNAVAILABLE -> ErrorCode.OFFLINE
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> ErrorCode.FORBIDDEN
        FirebaseFirestoreException.Code.UNAUTHENTICATED -> ErrorCode.UNAUTHENTICATED
        FirebaseFirestoreException.Code.NOT_FOUND -> ErrorCode.NOT_FOUND
        FirebaseFirestoreException.Code.ABORTED,
        FirebaseFirestoreException.Code.FAILED_PRECONDITION -> ErrorCode.CONFLICT
        FirebaseFirestoreException.Code.INVALID_ARGUMENT -> ErrorCode.INVALID_INPUT
        FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> ErrorCode.QUOTA_EXCEEDED
        else -> ErrorCode.UNAVAILABLE
    }
    is StorageException -> when (errorCode) {
        StorageException.ERROR_RETRY_LIMIT_EXCEEDED -> ErrorCode.OFFLINE
        StorageException.ERROR_NOT_AUTHORIZED -> ErrorCode.FORBIDDEN
        StorageException.ERROR_NOT_AUTHENTICATED -> ErrorCode.UNAUTHENTICATED
        StorageException.ERROR_OBJECT_NOT_FOUND,
        StorageException.ERROR_BUCKET_NOT_FOUND -> ErrorCode.NOT_FOUND
        StorageException.ERROR_QUOTA_EXCEEDED -> ErrorCode.QUOTA_EXCEEDED
        else -> if (cause is java.io.IOException) ErrorCode.OFFLINE else ErrorCode.UNAVAILABLE
    }
    is java.net.UnknownHostException, is java.net.ConnectException -> ErrorCode.OFFLINE
    else -> ErrorCode.UNAVAILABLE
}
