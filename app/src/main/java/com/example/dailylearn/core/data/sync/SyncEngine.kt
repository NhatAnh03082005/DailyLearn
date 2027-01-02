package com.example.dailylearn.core.data.sync

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.ProfileKind
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where a kind of data lives. A null [workspaceId] means the whole account. */
data class SyncScope(val userId: String, val workspaceId: String?, val entityType: String)

/** Copy that the server and this device last agreed on. A null [payload] is a deletion. */
data class SyncState(val entityId: String, val revision: Long, val payload: String?)

data class RemoteRecord(val entityId: String, val revision: Long, val payload: String?)
data class RemoteChanges(val records: List<RemoteRecord>, val cursor: Long)

interface SyncRemote {
    /** Records changed since [cursor]. May repeat records that were already returned. */
    suspend fun changesSince(scope: SyncScope, cursor: Long): RemoteChanges

    /** Writes the next revision. Returns the stored record when it is no longer at [revision], or null on success. */
    suspend fun push(scope: SyncScope, entityId: String, revision: Long, payload: String?): RemoteRecord?
}

interface SyncStateStore {
    suspend fun states(scope: SyncScope): List<SyncState>
    suspend fun save(scope: SyncScope, state: SyncState)
    suspend fun cursor(scope: SyncScope): Long
    suspend fun saveCursor(scope: SyncScope, cursor: Long)
    suspend fun addConflicts(session: StudySession, entityType: String, entityId: String, conflicts: List<MergeConflict>)
}

/** F-TK04: brings one profile's local data and its server copy to the same state. */
class SyncEngine(
    private val participants: List<SyncParticipant>,
    private val remote: SyncRemote,
    private val store: SyncStateStore,
    private val checkActive: (StudySession) -> Unit,
) {
    private val running = Mutex()

    suspend fun pendingCount(session: StudySession): Int = participants.sumOf { participant ->
        val states = store.states(participant.scope(session)).associateBy { it.entityId }
        val local = participant.snapshot(session)
        participant.pendingIds(local, states).size
    }

    suspend fun sync(session: StudySession) {
        if (session.profileKind == ProfileKind.GUEST) throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        running.withLock { participants.forEach { sync(session, it) } }
    }

    private suspend fun sync(session: StudySession, participant: SyncParticipant) {
        val scope = participant.scope(session)
        var rejected: StudyDataException? = null
        repeat(MAX_ROUNDS) {
            checkActive(session)
            var settled = true
            val changes = remote.changesSince(scope, store.cursor(scope))
            for (record in changes.records) settled = reconcile(session, participant, record) && settled
            // Keep the cursor when a record was skipped, so the next round reads it again.
            if (settled) store.saveCursor(scope, changes.cursor)

            rejected = null
            val states = store.states(scope).associateBy { it.entityId }
            val local = participant.snapshot(session)
            for (id in participant.pendingIds(local, states)) {
                checkActive(session)
                val revision = states[id]?.revision ?: 0
                try {
                    val newer = remote.push(scope, id, revision, local[id])
                    if (newer == null) {
                        store.save(scope, SyncState(id, revision + 1, participant.baseOf(local[id])))
                    } else {
                        reconcile(session, participant, newer)
                        settled = false
                    }
                } catch (failure: StudyDataException) {
                    // One unacceptable record, for example an oversized deck, must not block the others.
                    if (failure.code != ErrorCode.INVALID_INPUT) throw failure
                    rejected = failure
                }
            }
            if (settled) {
                rejected?.let { throw it }
                return
            }
        }
        throw rejected ?: StudyDataException(ErrorCode.CONFLICT)
    }

    /** Returns false when the learner edited the entity while it was being merged. */
    private suspend fun reconcile(session: StudySession, participant: SyncParticipant, record: RemoteRecord): Boolean {
        checkActive(session)
        val scope = participant.scope(session)
        val id = record.entityId
        val state = store.states(scope).firstOrNull { it.entityId == id }
        if (state != null && state.revision >= record.revision) return true
        val base = state?.payload
        val local = participant.snapshot(session)[id]
        var conflicts = emptyList<MergeConflict>()
        val target = when {
            participant.appendOnly -> local ?: record.payload
            local == base -> record.payload
            // An edit wins over a deletion made on the other device.
            local == null -> record.payload
            record.payload == null || local == record.payload -> local
            else -> participant.merge(base, local, record.payload).also { conflicts = it.conflicts }.payload
        }
        if (target != local && !participant.apply(session, id, local, target)) return false
        store.addConflicts(session, participant.entityType, id, conflicts)
        store.save(scope, SyncState(id, record.revision, participant.baseOf(record.payload)))
        return true
    }

    private fun SyncParticipant.pendingIds(local: Map<String, String>, states: Map<String, SyncState>): List<String> =
        if (appendOnly) local.keys.filter { it !in states }
        else (local.keys + states.keys).filter { local[it] != states[it]?.payload }

    // Results never change, so the agreed copy does not need to be stored twice.
    private fun SyncParticipant.baseOf(payload: String?) = if (appendOnly) null else payload

    private fun SyncParticipant.scope(session: StudySession) =
        SyncScope(session.userId, session.workspaceId.takeIf { perWorkspace }, entityType)

    private companion object {
        const val MAX_ROUNDS = 4
    }
}
