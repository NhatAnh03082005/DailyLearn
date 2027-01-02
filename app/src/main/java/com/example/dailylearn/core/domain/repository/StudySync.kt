package com.example.dailylearn.core.domain.repository

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.flow.Flow

/** One of two versions that were edited on different devices. */
data class SyncVersion(val itemId: String, val text: String)

/** F-TK04: both versions are already saved; the learner may keep both or remove one. */
data class SyncConflict(val conflictId: String, val local: SyncVersion, val remote: SyncVersion)

data class SyncSummary(
    val pendingCount: Int = 0,
    val lastSyncedAtMillis: Long? = null,
    val lastError: ErrorCode? = null,
    val conflicts: List<SyncConflict> = emptyList(),
)

/** F-TK04 status and actions for one signed-in profile. Guests never sync. */
interface StudySync {
    fun observe(session: StudySession): Flow<SyncSummary>

    /** Queues a sync that runs when the device is online. */
    fun request(session: StudySession)

    /** Removes the other version of a conflict, or keeps both when [keepItemId] is null. */
    suspend fun resolve(session: StudySession, conflictId: String, keepItemId: String?)
}
