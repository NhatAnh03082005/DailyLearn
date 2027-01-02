package com.example.dailylearn.core.data.sync

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.example.dailylearn.core.model.StudySession
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sync_states", primaryKeys = ["userId", "workspaceId", "entityType", "entityId"])
data class SyncStateRow(
    val userId: String, val workspaceId: String, val entityType: String, val entityId: String,
    val revision: Long, val payload: String?,
)

@Entity(tableName = "sync_cursors", primaryKeys = ["userId", "workspaceId", "entityType"])
data class SyncCursorRow(val userId: String, val workspaceId: String, val entityType: String, val cursor: Long)

@Entity(tableName = "sync_conflicts", primaryKeys = ["userId", "workspaceId", "conflictId"])
data class SyncConflictRow(
    val userId: String, val workspaceId: String, val conflictId: String, val entityType: String, val entityId: String,
    val localItemId: String, val localText: String, val remoteItemId: String, val remoteText: String,
)

@Entity(tableName = "sync_status", primaryKeys = ["userId", "workspaceId"])
data class SyncStatusRow(
    val userId: String, val workspaceId: String, val lastSyncedAtMillis: Long?, val lastError: String?,
)

@Dao
interface SyncDao {
    @Query("SELECT * FROM sync_states WHERE userId=:user AND workspaceId=:workspace AND entityType=:type")
    suspend fun states(user: String, workspace: String, type: String): List<SyncStateRow>

    @Upsert suspend fun save(row: SyncStateRow)

    @Query("SELECT cursor FROM sync_cursors WHERE userId=:user AND workspaceId=:workspace AND entityType=:type")
    suspend fun cursor(user: String, workspace: String, type: String): Long?

    @Upsert suspend fun save(row: SyncCursorRow)
    @Upsert suspend fun save(row: SyncConflictRow)

    @Query("SELECT * FROM sync_conflicts WHERE userId=:user AND workspaceId=:workspace ORDER BY rowid")
    fun conflicts(user: String, workspace: String): Flow<List<SyncConflictRow>>

    @Query("SELECT * FROM sync_conflicts WHERE userId=:user AND workspaceId=:workspace AND conflictId=:id")
    suspend fun conflict(user: String, workspace: String, id: String): SyncConflictRow?

    @Query("DELETE FROM sync_conflicts WHERE userId=:user AND workspaceId=:workspace AND conflictId=:id")
    suspend fun removeConflict(user: String, workspace: String, id: String)

    @Upsert suspend fun save(row: SyncStatusRow)

    @Query("SELECT * FROM sync_status WHERE userId=:user AND workspaceId=:workspace")
    fun status(user: String, workspace: String): Flow<SyncStatusRow?>

    @Query("SELECT COUNT(*) FROM sync_states")
    fun changes(): Flow<Int>
}

@Database(
    entities = [SyncStateRow::class, SyncCursorRow::class, SyncConflictRow::class, SyncStatusRow::class], version = 1,
)
abstract class SyncDatabase : RoomDatabase() {
    abstract fun sync(): SyncDao

    companion object {
        @Volatile private var instance: SyncDatabase? = null

        // Not backed up: a restored device must compare with the server again instead of trusting old revisions.
        fun get(context: Context): SyncDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, SyncDatabase::class.java,
                File(context.noBackupFilesDir, "study-sync.db").absolutePath,
            ).build().also { instance = it }
        }
    }
}

class RoomSyncStateStore(private val dao: SyncDao) : SyncStateStore {
    private val SyncScope.workspace get() = workspaceId.orEmpty()

    override suspend fun states(scope: SyncScope) = dao.states(scope.userId, scope.workspace, scope.entityType)
        .map { SyncState(it.entityId, it.revision, it.payload) }

    override suspend fun save(scope: SyncScope, state: SyncState) = dao.save(SyncStateRow(
        scope.userId, scope.workspace, scope.entityType, state.entityId, state.revision, state.payload,
    ))

    override suspend fun cursor(scope: SyncScope) = dao.cursor(scope.userId, scope.workspace, scope.entityType) ?: 0

    override suspend fun saveCursor(scope: SyncScope, cursor: Long) =
        dao.save(SyncCursorRow(scope.userId, scope.workspace, scope.entityType, cursor))

    override suspend fun addConflicts(
        session: StudySession, entityType: String, entityId: String, conflicts: List<MergeConflict>,
    ) = conflicts.forEach {
        // The same pair always gets the same ID, so repeating a merge does not ask twice.
        val id = UUID.nameUUIDFromBytes("$entityId/${it.local.itemId}/${it.remote.itemId}".toByteArray()).toString()
        dao.save(SyncConflictRow(session.userId, session.workspaceId, id, entityType, entityId,
            it.local.itemId, it.local.text, it.remote.itemId, it.remote.text))
    }
}
