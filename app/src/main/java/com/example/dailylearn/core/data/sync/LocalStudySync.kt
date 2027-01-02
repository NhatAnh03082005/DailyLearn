package com.example.dailylearn.core.data.sync

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.StudySync
import com.example.dailylearn.core.domain.repository.SyncConflict
import com.example.dailylearn.core.domain.repository.SyncSummary
import com.example.dailylearn.core.domain.repository.SyncVersion
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

class LocalStudySync(
    private val participants: List<SyncParticipant>,
    private val engine: SyncEngine,
    private val dao: SyncDao,
    private val schedule: (StudySession) -> Unit,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : StudySync {
    val localChanges: Flow<Unit> = merge(*participants.map { it.changes }.toTypedArray()).map { }

    override fun observe(session: StudySession): Flow<SyncSummary> {
        val pending = merge(localChanges, dao.changes()).conflate().map { engine.pendingCount(session) }
        return combine(pending, dao.status(session.userId, session.workspaceId),
            dao.conflicts(session.userId, session.workspaceId)) { count, status, conflicts ->
            SyncSummary(
                count, status?.lastSyncedAtMillis,
                status?.lastError?.let { name -> ErrorCode.entries.firstOrNull { it.name == name } ?: ErrorCode.UNAVAILABLE },
                conflicts.map {
                    SyncConflict(it.conflictId, SyncVersion(it.localItemId, it.localText),
                        SyncVersion(it.remoteItemId, it.remoteText))
                },
            )
        }.flowOn(Dispatchers.IO)
    }

    override fun request(session: StudySession) = schedule(session)

    override suspend fun resolve(session: StudySession, conflictId: String, keepItemId: String?) {
        val row = dao.conflict(session.userId, session.workspaceId, conflictId) ?: return
        val removed = when (keepItemId) {
            null -> null
            row.localItemId -> row.remoteItemId
            row.remoteItemId -> row.localItemId
            else -> throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        if (removed != null) {
            participants.first { it.entityType == row.entityType }.removeItem(session, row.entityId, removed)
        }
        dao.removeConflict(session.userId, session.workspaceId, conflictId)
    }

    /** Runs one sync and stores its outcome for the status screen. */
    suspend fun run(session: StudySession) {
        val previous = dao.status(session.userId, session.workspaceId).first()?.lastSyncedAtMillis
        try {
            engine.sync(session)
            dao.save(SyncStatusRow(session.userId, session.workspaceId, nowMillis(), null))
        } catch (failure: StudyDataException) {
            dao.save(SyncStatusRow(session.userId, session.workspaceId, previous, failure.code.name))
            throw failure
        }
    }
}
