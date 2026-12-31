package com.example.dailylearn.feature.groupchat.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.StorageException
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

private val direct = Executor { it.run() }

internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener(direct) { task ->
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

internal fun Throwable.toErrorCode(): ErrorCode = when (this) {
    is StudyDataException -> code
    is FirebaseNetworkException, is java.net.UnknownHostException, is java.net.ConnectException -> ErrorCode.OFFLINE
    is StorageException -> when (errorCode) {
        StorageException.ERROR_NOT_AUTHENTICATED -> ErrorCode.UNAUTHENTICATED
        StorageException.ERROR_NOT_AUTHORIZED -> ErrorCode.FORBIDDEN
        StorageException.ERROR_OBJECT_NOT_FOUND -> ErrorCode.NOT_FOUND
        StorageException.ERROR_QUOTA_EXCEEDED -> ErrorCode.QUOTA_EXCEEDED
        else -> ErrorCode.UNAVAILABLE
    }
    is FirebaseFirestoreException -> when (code) {
        FirebaseFirestoreException.Code.UNAVAILABLE -> ErrorCode.OFFLINE
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> ErrorCode.FORBIDDEN
        FirebaseFirestoreException.Code.UNAUTHENTICATED -> ErrorCode.UNAUTHENTICATED
        FirebaseFirestoreException.Code.NOT_FOUND -> ErrorCode.NOT_FOUND
        FirebaseFirestoreException.Code.ABORTED, FirebaseFirestoreException.Code.FAILED_PRECONDITION -> ErrorCode.CONFLICT
        FirebaseFirestoreException.Code.INVALID_ARGUMENT -> ErrorCode.INVALID_INPUT
        FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> ErrorCode.QUOTA_EXCEEDED
        else -> ErrorCode.UNAVAILABLE
    }
    else -> ErrorCode.UNAVAILABLE
}
