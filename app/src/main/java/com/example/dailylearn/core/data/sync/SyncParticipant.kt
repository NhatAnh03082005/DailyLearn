package com.example.dailylearn.core.data.sync

import com.example.dailylearn.core.domain.repository.SyncVersion
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.flow.Flow

data class MergeConflict(val local: SyncVersion, val remote: SyncVersion)
data class SyncMerge(val payload: String, val conflicts: List<MergeConflict> = emptyList())

/**
 * One kind of local data that follows the learner across devices (C1). The owner exposes its current rows as opaque
 * payloads; [SyncEngine] finds edits and deletions by comparing them with the last synced copy, so owners do not
 * need sync columns in their own tables. The same data must always encode to the same payload.
 */
interface SyncParticipant {
    val entityType: String

    /** False when the data belongs to the account as a whole, such as study days. */
    val perWorkspace: Boolean get() = true

    /** True for results that never change after they are saved. They are united by ID and never deleted. */
    val appendOnly: Boolean get() = false

    /** Emits after any local change. */
    val changes: Flow<*>

    suspend fun snapshot(session: StudySession): Map<String, String>

    /**
     * Replaces the entity if it still equals [expected]; a null [payload] deletes it. Returns false without writing
     * when the learner changed it in the meantime. Repeating a call is safe.
     */
    suspend fun apply(session: StudySession, entityId: String, expected: String?, payload: String?): Boolean

    /** Combines edits from two devices without losing either. [base] is null when the copies never synced. */
    fun merge(base: String?, local: String, remote: String): SyncMerge = SyncMerge(local)

    /** Removes the version the learner did not keep. */
    suspend fun removeItem(session: StudySession, entityId: String, itemId: String) = Unit
}
