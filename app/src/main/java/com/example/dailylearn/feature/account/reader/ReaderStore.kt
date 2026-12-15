package com.example.dailylearn.feature.account.reader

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
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.data.BookmarkEntity
import com.example.dailylearn.feature.account.data.FirestorePaths
import com.example.dailylearn.feature.account.data.ReaderDao
import com.example.dailylearn.feature.account.data.ReadingPositionEntity
import com.example.dailylearn.feature.account.data.int
import com.example.dailylearn.feature.account.firebase.await
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal data class ReadingState(
    val documentVersion: Int,
    val pageNumber: Int,
    val positionUpdatedAtMillis: Long,
    val bookmarks: List<Int>,
    val bookmarksUpdatedAtMillis: Long,
)

/** Reading position and bookmarks for the reader (F02), kept on the device and synced across devices. */
internal interface ReadingStateStore {
    suspend fun load(session: StudySession, documentId: String): ReadingState?

    fun observeBookmarks(session: StudySession, documentId: String): Flow<List<Int>>

    suspend fun savePosition(session: StudySession, documentId: String, documentVersion: Int, pageNumber: Int)

    suspend fun setBookmarked(
        session: StudySession, documentId: String, documentVersion: Int, pageNumber: Int, bookmarked: Boolean,
    )

    /** Pulls the copy saved from other devices and keeps whichever side changed last. */
    suspend fun syncFromRemote(session: StudySession, documentId: String)
}

/** Last-write-wins merge, applied separately to the position and to the bookmark list. */
internal object ReadingStateMerge {
    fun merge(local: ReadingState?, remote: ReadingState?): ReadingState? = when {
        local == null -> remote
        remote == null -> local
        else -> {
            val position = if (remote.positionUpdatedAtMillis > local.positionUpdatedAtMillis) remote else local
            val bookmarks = if (remote.bookmarksUpdatedAtMillis > local.bookmarksUpdatedAtMillis) remote else local
            ReadingState(
                documentVersion = position.documentVersion,
                pageNumber = position.pageNumber,
                positionUpdatedAtMillis = position.positionUpdatedAtMillis,
                bookmarks = bookmarks.bookmarks.distinct().sorted(),
                bookmarksUpdatedAtMillis = bookmarks.bookmarksUpdatedAtMillis,
            )
        }
    }
}

internal class ReaderStore(
    context: Context,
    private val dao: ReaderDao,
    private val paths: FirestorePaths?,
    private val clock: () -> Long = System::currentTimeMillis,
) : ReadingStateStore {
    private val appContext = context.applicationContext

    override suspend fun load(session: StudySession, documentId: String): ReadingState? {
        val position = dao.position(session.userId, session.workspaceId, documentId) ?: return null
        return position.toState(dao.bookmarks(session.userId, session.workspaceId, documentId).map { it.pageNumber })
    }

    override fun observeBookmarks(session: StudySession, documentId: String): Flow<List<Int>> =
        dao.observeBookmarks(session.userId, session.workspaceId, documentId).map { list -> list.map { it.pageNumber } }

    override suspend fun savePosition(session: StudySession, documentId: String, documentVersion: Int, pageNumber: Int) {
        val existing = dao.position(session.userId, session.workspaceId, documentId)
        if (existing?.pageNumber == pageNumber && existing.documentVersion == documentVersion) return
        dao.savePosition(
            ReadingPositionEntity(
                userId = session.userId,
                workspaceId = session.workspaceId,
                documentId = documentId,
                documentVersion = documentVersion,
                pageNumber = pageNumber,
                positionUpdatedAtMillis = clock(),
                bookmarksUpdatedAtMillis = existing?.bookmarksUpdatedAtMillis ?: 0L,
                pendingSync = true,
            )
        )
        scheduleSync(session.userId)
    }

    override suspend fun setBookmarked(
        session: StudySession, documentId: String, documentVersion: Int, pageNumber: Int, bookmarked: Boolean,
    ) {
        if (bookmarked) {
            dao.insertBookmark(BookmarkEntity(session.userId, session.workspaceId, documentId, pageNumber, clock()))
        } else {
            dao.deleteBookmark(session.userId, session.workspaceId, documentId, pageNumber)
        }
        val existing = dao.position(session.userId, session.workspaceId, documentId)
        dao.savePosition(
            ReadingPositionEntity(
                userId = session.userId,
                workspaceId = session.workspaceId,
                documentId = documentId,
                documentVersion = existing?.documentVersion ?: documentVersion,
                pageNumber = existing?.pageNumber ?: pageNumber,
                positionUpdatedAtMillis = existing?.positionUpdatedAtMillis ?: 0L,
                bookmarksUpdatedAtMillis = clock(),
                pendingSync = true,
            )
        )
        scheduleSync(session.userId)
    }

    override suspend fun syncFromRemote(session: StudySession, documentId: String) {
        val reference = paths?.readingState(session.userId, session.workspaceId, documentId) ?: return
        val snapshot = reference.get().await()
        if (!snapshot.exists()) return
        @Suppress("UNCHECKED_CAST")
        val remote = ReadingState(
            documentVersion = snapshot.int("documentVersion") ?: 1,
            pageNumber = snapshot.int("pageNumber") ?: 1,
            positionUpdatedAtMillis = snapshot.getLong("positionUpdatedAtMillis") ?: 0L,
            bookmarks = (snapshot.get("bookmarks") as? List<Number>)?.map { it.toInt() }.orEmpty(),
            bookmarksUpdatedAtMillis = snapshot.getLong("bookmarksUpdatedAtMillis") ?: 0L,
        )
        val local = load(session, documentId)
        val merged = ReadingStateMerge.merge(local, remote) ?: return
        if (merged == local) return
        val needsPush = local != null && (local.positionUpdatedAtMillis > remote.positionUpdatedAtMillis ||
            local.bookmarksUpdatedAtMillis > remote.bookmarksUpdatedAtMillis)
        dao.savePosition(
            ReadingPositionEntity(
                session.userId, session.workspaceId, documentId, merged.documentVersion, merged.pageNumber,
                merged.positionUpdatedAtMillis, merged.bookmarksUpdatedAtMillis, needsPush,
            )
        )
        dao.replaceBookmarks(
            session.userId, session.workspaceId, documentId,
            merged.bookmarks.map { BookmarkEntity(session.userId, session.workspaceId, documentId, it, clock()) },
        )
        if (needsPush) scheduleSync(session.userId)
    }

    /** Sends every pending change of [userId]; used by [ReaderSyncWorker]. */
    suspend fun pushPending(userId: String) {
        val firestorePaths = paths ?: return
        dao.pendingSync(userId).forEach { position ->
            val bookmarks = dao.bookmarks(position.userId, position.workspaceId, position.documentId).map { it.pageNumber }
            firestorePaths.readingState(position.userId, position.workspaceId, position.documentId).set(
                mapOf(
                    "documentId" to position.documentId,
                    "documentVersion" to position.documentVersion,
                    "pageNumber" to position.pageNumber,
                    "positionUpdatedAtMillis" to position.positionUpdatedAtMillis,
                    "bookmarks" to bookmarks,
                    "bookmarksUpdatedAtMillis" to position.bookmarksUpdatedAtMillis,
                )
            ).await()
            dao.markSynced(
                position.userId, position.workspaceId, position.documentId,
                position.positionUpdatedAtMillis, position.bookmarksUpdatedAtMillis,
            )
        }
    }

    private fun scheduleSync(userId: String) {
        if (paths == null) return
        val request = OneTimeWorkRequestBuilder<ReaderSyncWorker>()
            .setInputData(workDataOf(ReaderSyncWorker.KEY_USER_ID to userId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(3, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(appContext)
            .enqueueUniqueWork("reader-sync-$userId", ExistingWorkPolicy.REPLACE, request)
    }
}

private fun ReadingPositionEntity.toState(bookmarks: List<Int>) =
    ReadingState(documentVersion, pageNumber, positionUpdatedAtMillis, bookmarks, bookmarksUpdatedAtMillis)

internal class ReaderSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val userId = inputData.getString(KEY_USER_ID) ?: return Result.failure()
        val services = AccountServices.get(applicationContext)
        // Never send one account's reading state with another account's credentials.
        if (services.firebaseAuth.currentUser?.uid != userId) return Result.failure()
        return try {
            services.reader.pushPending(userId)
            Result.success()
        } catch (canceled: CancellationException) {
            throw canceled
        } catch (_: Exception) {
            if (runAttemptCount < 5) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val KEY_USER_ID = "userId"
    }
}
