package com.example.dailylearn.core.data.sync

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.SyncVersion
import com.example.dailylearn.core.model.ProfileKind
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncEngineTest {
    private val session = StudySession("user", "", "math", "")
    private val server = FakeServer()
    private val a = Device()
    private val b = Device()

    private inner class Device(appendOnly: Boolean = false) {
        val data = FakeParticipant(appendOnly)
        val store = MemoryStore()
        var activeUser = session.userId
        val engine = SyncEngine(listOf(data), server, store) {
            if (it.userId != activeUser) throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        }
        fun sync() = runBlocking { engine.sync(session) }
        fun pending() = runBlocking { engine.pendingCount(session) }
    }

    @Test fun createsEditsAndDeletesReachTheOtherDevice() {
        a.data.rows["x"] = "1"
        assertEquals(1, a.pending())
        a.sync(); b.sync()
        assertEquals(0, a.pending())
        assertEquals(mapOf("x" to "1"), b.data.rows)
        b.data.rows["x"] = "2"
        b.sync(); a.sync()
        assertEquals("2", a.data.rows["x"])
        a.data.rows.remove("x")
        a.sync(); b.sync()
        assertTrue(b.data.rows.isEmpty())
        assertEquals(0, b.pending())
    }

    @Test fun editsOnBothDevicesAreMergedOnceAndConverge() {
        a.data.rows["x"] = "1"
        a.sync(); b.sync()
        a.data.rows["x"] = "a"
        b.data.rows["x"] = "b"
        a.sync(); b.sync(); a.sync()
        assertEquals("b+a", a.data.rows["x"])
        assertEquals(a.data.rows, b.data.rows)
        assertEquals(1, b.store.conflicts.size)
        assertEquals(0, a.store.conflicts.size)
        val writes = server.writes
        a.sync(); b.sync()
        assertEquals(writes, server.writes)
    }

    @Test fun anEditWinsOverADeletion() {
        a.data.rows["x"] = "1"
        a.data.rows["y"] = "1"
        a.sync(); b.sync()
        a.data.rows.remove("x")
        b.data.rows["x"] = "edited"
        b.data.rows.remove("y")
        a.data.rows["y"] = "edited"
        a.sync(); b.sync(); a.sync()
        assertEquals(mapOf("x" to "edited", "y" to "edited"), a.data.rows.toMap())
        assertEquals(a.data.rows, b.data.rows)
    }

    @Test fun repeatingAPushAfterALostReplyDoesNotDuplicateOrConflict() {
        a.data.rows["x"] = "1"
        server.loseNextReply = true
        assertThrows(StudyDataException::class.java) { a.sync() }
        a.sync()
        assertEquals(mapOf("x" to "1"), a.data.rows)
        assertEquals(1L, server.records.getValue("x").revision)
        assertEquals(0, a.pending())
        assertTrue(a.store.conflicts.isEmpty())
    }

    @Test fun aLocalEditDuringTheMergeIsNotOverwritten() {
        a.data.rows["x"] = "1"
        a.sync(); b.sync()
        a.data.rows["x"] = "a"
        a.sync()
        b.data.beforeApply = { b.data.rows["x"] = "typed" }
        b.sync(); a.sync()
        assertEquals("typed+a", b.data.rows["x"])
        assertEquals(a.data.rows, b.data.rows)
    }

    @Test fun resultsAreUnitedByIdAndNeverDeleted() {
        val first = Device(appendOnly = true)
        val second = Device(appendOnly = true)
        first.data.rows["r1"] = "1"
        second.data.rows["r1"] = "1"
        second.data.rows["r2"] = "2"
        first.sync(); second.sync(); first.sync()
        assertEquals(setOf("r1", "r2"), first.data.rows.keys)
        first.data.rows.remove("r2")
        first.sync(); second.sync()
        assertEquals(setOf("r1", "r2"), second.data.rows.keys)
        assertEquals(2, server.writes)
    }

    @Test fun oneRejectedRecordDoesNotBlockTheOthers() {
        a.data.rows["big"] = "too large"
        a.data.rows["x"] = "1"
        server.rejected = "big"
        val failure = assertThrows(StudyDataException::class.java) { a.sync() }
        assertEquals(ErrorCode.INVALID_INPUT, failure.code)
        assertEquals(setOf("x"), server.records.keys)
        assertEquals(1, a.pending())
    }

    @Test fun guestsAndSwitchedAccountsNeverSendData() {
        a.data.rows["x"] = "1"
        a.activeUser = "someone-else"
        assertThrows(StudyDataException::class.java) { a.sync() }
        a.activeUser = session.userId
        assertThrows(StudyDataException::class.java) {
            runBlocking { a.engine.sync(session.copy(profileKind = ProfileKind.GUEST)) }
        }
        assertTrue(server.records.isEmpty())
    }
}

private class FakeParticipant(override val appendOnly: Boolean) : SyncParticipant {
    val rows = linkedMapOf<String, String>()
    var beforeApply: (() -> Unit)? = null
    override val entityType = "fake"
    override val changes = flowOf(Unit)
    override suspend fun snapshot(session: StudySession) = rows.toMap()

    override suspend fun apply(session: StudySession, entityId: String, expected: String?, payload: String?): Boolean {
        beforeApply?.let { beforeApply = null; it() }
        if (rows[entityId] != expected) return false
        if (payload == null) rows.remove(entityId) else rows[entityId] = payload
        return true
    }

    override fun merge(base: String?, local: String, remote: String) =
        SyncMerge("$local+$remote", listOf(MergeConflict(SyncVersion("l", local), SyncVersion("r", remote))))
}

private class FakeServer : SyncRemote {
    val records = linkedMapOf<String, RemoteRecord>()
    var writes = 0
    var loseNextReply = false
    var rejected: String? = null

    override suspend fun changesSince(scope: SyncScope, cursor: Long) =
        RemoteChanges(records.values.toList(), writes.toLong())

    override suspend fun push(scope: SyncScope, entityId: String, revision: Long, payload: String?): RemoteRecord? {
        if (entityId == rejected) throw StudyDataException(ErrorCode.INVALID_INPUT)
        records[entityId]?.let { if (it.revision != revision) return it }
        records[entityId] = RemoteRecord(entityId, revision + 1, payload)
        writes++
        if (loseNextReply) {
            loseNextReply = false
            throw StudyDataException(ErrorCode.OFFLINE)
        }
        return null
    }
}

private class MemoryStore : SyncStateStore {
    private val states = mutableMapOf<Pair<SyncScope, String>, SyncState>()
    private val cursors = mutableMapOf<SyncScope, Long>()
    val conflicts = mutableListOf<MergeConflict>()
    override suspend fun states(scope: SyncScope) = states.filterKeys { it.first == scope }.values.toList()
    override suspend fun save(scope: SyncScope, state: SyncState) { states[scope to state.entityId] = state }
    override suspend fun cursor(scope: SyncScope) = cursors[scope] ?: 0
    override suspend fun saveCursor(scope: SyncScope, cursor: Long) { cursors[scope] = cursor }
    override suspend fun addConflicts(
        session: StudySession, entityType: String, entityId: String, conflicts: List<MergeConflict>,
    ) { this.conflicts += conflicts }
}
