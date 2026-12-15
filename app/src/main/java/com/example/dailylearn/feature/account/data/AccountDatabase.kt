package com.example.dailylearn.feature.account.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray

internal enum class LocalTaskState { QUEUED, RUNNING, FAILED }

/** Durable upload queue for F04. The file is copied into app storage before WorkManager runs the upload. */
@Entity(tableName = "upload_tasks", primaryKeys = ["documentId"])
internal data class UploadTaskEntity(
    val documentId: String,
    val userId: String,
    val workspaceId: String,
    val documentVersion: Int,
    val localPath: String,
    val fileName: String,
    val mimeType: String,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val ocrPages: List<String>,
    val state: LocalTaskState,
    val failureCode: String? = null,
    val createdAtMillis: Long,
)

/** F02 last reading position for one document in one workspace. */
@Entity(tableName = "reading_positions", primaryKeys = ["userId", "workspaceId", "documentId"])
internal data class ReadingPositionEntity(
    val userId: String,
    val workspaceId: String,
    val documentId: String,
    val documentVersion: Int,
    val pageNumber: Int,
    val positionUpdatedAtMillis: Long,
    val bookmarksUpdatedAtMillis: Long,
    val pendingSync: Boolean,
)

@Entity(tableName = "bookmarks", primaryKeys = ["userId", "workspaceId", "documentId", "pageNumber"])
internal data class BookmarkEntity(
    val userId: String,
    val workspaceId: String,
    val documentId: String,
    val pageNumber: Int,
    val createdAtMillis: Long,
)

internal enum class OfflineStatus { DOWNLOADING, READY, FAILED }

/** F02 offline copy of a document version, listed per workspace on the offline downloads screen. */
@Entity(tableName = "offline_documents", primaryKeys = ["userId", "workspaceId", "documentId"])
internal data class OfflineDocumentEntity(
    val userId: String,
    val workspaceId: String,
    val workspaceName: String,
    val documentId: String,
    val documentVersion: Int,
    val fileName: String,
    val mimeType: String,
    val storagePath: String,
    val pageCount: Int,
    val localPath: String,
    val fileSizeBytes: Long,
    val status: OfflineStatus,
    val failureCode: String? = null,
    val updatedAtMillis: Long,
)

@Dao
internal interface UploadTaskDao {
    @Upsert
    suspend fun save(task: UploadTaskEntity)

    @Query("SELECT * FROM upload_tasks WHERE documentId = :documentId")
    suspend fun find(documentId: String): UploadTaskEntity?

    @Query("SELECT * FROM upload_tasks WHERE userId = :userId AND workspaceId = :workspaceId")
    fun observe(userId: String, workspaceId: String): Flow<List<UploadTaskEntity>>

    @Query("UPDATE upload_tasks SET state = :state, failureCode = :failureCode WHERE documentId = :documentId")
    suspend fun setState(documentId: String, state: LocalTaskState, failureCode: String? = null)

    @Query("DELETE FROM upload_tasks WHERE documentId = :documentId")
    suspend fun delete(documentId: String)
}

@Dao
internal interface ReaderDao {
    @Query(
        "SELECT * FROM reading_positions WHERE userId = :userId AND workspaceId = :workspaceId " +
            "AND documentId = :documentId"
    )
    suspend fun position(userId: String, workspaceId: String, documentId: String): ReadingPositionEntity?

    @Upsert
    suspend fun savePosition(position: ReadingPositionEntity)

    @Query("SELECT * FROM reading_positions WHERE userId = :userId AND pendingSync = 1")
    suspend fun pendingSync(userId: String): List<ReadingPositionEntity>

    @Query(
        "UPDATE reading_positions SET pendingSync = 0 WHERE userId = :userId AND workspaceId = :workspaceId " +
            "AND documentId = :documentId AND positionUpdatedAtMillis = :positionUpdatedAtMillis " +
            "AND bookmarksUpdatedAtMillis = :bookmarksUpdatedAtMillis"
    )
    suspend fun markSynced(
        userId: String, workspaceId: String, documentId: String,
        positionUpdatedAtMillis: Long, bookmarksUpdatedAtMillis: Long,
    )

    @Query(
        "SELECT * FROM bookmarks WHERE userId = :userId AND workspaceId = :workspaceId AND documentId = :documentId " +
            "ORDER BY pageNumber"
    )
    fun observeBookmarks(userId: String, workspaceId: String, documentId: String): Flow<List<BookmarkEntity>>

    @Query(
        "SELECT * FROM bookmarks WHERE userId = :userId AND workspaceId = :workspaceId AND documentId = :documentId " +
            "ORDER BY pageNumber"
    )
    suspend fun bookmarks(userId: String, workspaceId: String, documentId: String): List<BookmarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity)

    @Query(
        "DELETE FROM bookmarks WHERE userId = :userId AND workspaceId = :workspaceId AND documentId = :documentId " +
            "AND pageNumber = :pageNumber"
    )
    suspend fun deleteBookmark(userId: String, workspaceId: String, documentId: String, pageNumber: Int)

    @Query("DELETE FROM bookmarks WHERE userId = :userId AND workspaceId = :workspaceId AND documentId = :documentId")
    suspend fun clearBookmarks(userId: String, workspaceId: String, documentId: String)

    @Transaction
    suspend fun replaceBookmarks(
        userId: String, workspaceId: String, documentId: String, bookmarks: List<BookmarkEntity>,
    ) {
        clearBookmarks(userId, workspaceId, documentId)
        bookmarks.forEach { insertBookmark(it) }
    }
}

@Dao
internal interface OfflineDocumentDao {
    @Query("SELECT * FROM offline_documents WHERE userId = :userId ORDER BY workspaceName, fileName")
    fun observeAll(userId: String): Flow<List<OfflineDocumentEntity>>

    @Query(
        "SELECT * FROM offline_documents WHERE userId = :userId AND workspaceId = :workspaceId " +
            "AND documentId = :documentId"
    )
    suspend fun find(userId: String, workspaceId: String, documentId: String): OfflineDocumentEntity?

    @Upsert
    suspend fun save(document: OfflineDocumentEntity)

    @Query(
        "UPDATE offline_documents SET status = :status, failureCode = :failureCode, fileSizeBytes = :fileSizeBytes, " +
            "updatedAtMillis = :updatedAtMillis WHERE userId = :userId AND workspaceId = :workspaceId " +
            "AND documentId = :documentId AND documentVersion = :documentVersion"
    )
    suspend fun setStatus(
        userId: String, workspaceId: String, documentId: String, documentVersion: Int,
        status: OfflineStatus, failureCode: String?, fileSizeBytes: Long, updatedAtMillis: Long,
    ): Int

    @Query("DELETE FROM offline_documents WHERE userId = :userId AND workspaceId = :workspaceId AND documentId = :documentId")
    suspend fun delete(userId: String, workspaceId: String, documentId: String)
}

internal class AccountConverters {
    @TypeConverter
    fun pagesToJson(pages: List<String>): String = JSONArray(pages).toString()

    @TypeConverter
    fun jsonToPages(json: String): List<String> = JSONArray(json).let { array -> List(array.length()) { array.getString(it) } }
}

@Database(
    entities = [UploadTaskEntity::class, ReadingPositionEntity::class, BookmarkEntity::class, OfflineDocumentEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(AccountConverters::class)
internal abstract class AccountDatabase : RoomDatabase() {
    abstract fun uploads(): UploadTaskDao
    abstract fun reader(): ReaderDao
    abstract fun offline(): OfflineDocumentDao

    companion object {
        @Volatile
        private var instance: AccountDatabase? = null

        fun get(context: Context): AccountDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AccountDatabase::class.java, "account.db")
                .build().also { instance = it }
        }
    }
}
