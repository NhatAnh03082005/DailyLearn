package com.example.dailylearn.feature.account.reader.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.example.dailylearn.feature.account.reader.domain.ReaderNotePage
import com.example.dailylearn.feature.account.reader.domain.ReaderNotes
import java.io.File

@Entity(tableName = "reader_notes", primaryKeys = ["userId", "workspaceId", "documentId", "documentVersion", "pageNumber"])
internal data class ReaderNoteEntity(
    val userId: String,
    val workspaceId: String,
    val documentId: String,
    val documentVersion: Int,
    val pageNumber: Int,
    val text: String,
)

@Dao
internal interface ReaderNotesDao {
    @Query(
        """SELECT text FROM reader_notes WHERE userId = :userId AND workspaceId = :workspaceId
           AND documentId = :documentId AND documentVersion = :version AND pageNumber = :page""",
    )
    suspend fun read(userId: String, workspaceId: String, documentId: String, version: Int, page: Int): String?

    @Upsert
    suspend fun upsert(note: ReaderNoteEntity)

    @Query(
        """DELETE FROM reader_notes WHERE userId = :userId AND workspaceId = :workspaceId
           AND documentId = :documentId AND documentVersion = :version AND pageNumber = :page""",
    )
    suspend fun delete(userId: String, workspaceId: String, documentId: String, version: Int, page: Int)
}

@Database(entities = [ReaderNoteEntity::class], version = 1)
internal abstract class ReaderNotesDatabase : RoomDatabase() {
    abstract fun notes(): ReaderNotesDao

    companion object {
        @Volatile
        private var database: ReaderNotesDatabase? = null

        fun get(context: Context): ReaderNotesDatabase = database ?: synchronized(this) {
            database ?: Room.databaseBuilder(
                context.applicationContext,
                ReaderNotesDatabase::class.java,
                File(context.noBackupFilesDir, "daily-learn-reader-notes.db").absolutePath,
            ).build().also { database = it }
        }
    }
}

internal class LocalReaderNotes(private val dao: ReaderNotesDao) : ReaderNotes {
    override suspend fun load(page: ReaderNotePage): String? =
        dao.read(page.userId, page.workspaceId, page.documentId, page.documentVersion, page.pageNumber)

    override suspend fun save(page: ReaderNotePage, text: String) {
        dao.upsert(
            ReaderNoteEntity(page.userId, page.workspaceId, page.documentId, page.documentVersion, page.pageNumber, text),
        )
    }

    override suspend fun delete(page: ReaderNotePage) {
        dao.delete(page.userId, page.workspaceId, page.documentId, page.documentVersion, page.pageNumber)
    }
}
