package com.example.dailylearn.feature.groupchat.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import java.io.File
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "file_outbox", primaryKeys = ["userId", "workspaceId", "messageId"])
internal data class OutgoingFile(
    val userId: String, val workspaceId: String, val roomId: String, val messageId: String,
    val attachmentId: String, val name: String, val mime: String, val sizeBytes: Long,
    val sha256: String, val createdAtMillis: Long, val error: String? = null,
)

@Entity(tableName = "deck_outbox", primaryKeys = ["userId", "workspaceId", "messageId"])
internal data class OutgoingDeck(
    val userId: String, val workspaceId: String, val roomId: String, val messageId: String,
    val title: String, val payload: String, val createdAtMillis: Long, val error: String? = null,
)

@Dao
internal interface ChatFileOutboxDao {
    @Insert suspend fun insert(row: OutgoingFile)
    @Query("SELECT * FROM file_outbox WHERE userId = :userId AND workspaceId = :workspaceId AND roomId = :roomId ORDER BY createdAtMillis")
    fun observe(userId: String, workspaceId: String, roomId: String): Flow<List<OutgoingFile>>
    @Query("SELECT * FROM file_outbox WHERE userId = :userId AND workspaceId = :workspaceId AND roomId = :roomId AND messageId = :messageId")
    suspend fun find(userId: String, workspaceId: String, roomId: String, messageId: String): OutgoingFile?
    @Query("UPDATE file_outbox SET error = :error WHERE userId = :userId AND workspaceId = :workspaceId AND messageId = :messageId")
    suspend fun setError(userId: String, workspaceId: String, messageId: String, error: String?)
    @Query("DELETE FROM file_outbox WHERE userId = :userId AND workspaceId = :workspaceId AND messageId = :messageId")
    suspend fun delete(userId: String, workspaceId: String, messageId: String)
    @Insert suspend fun insertDeck(row: OutgoingDeck)
    @Query("SELECT * FROM deck_outbox WHERE userId = :userId AND workspaceId = :workspaceId AND roomId = :roomId ORDER BY createdAtMillis")
    fun observeDecks(userId: String, workspaceId: String, roomId: String): Flow<List<OutgoingDeck>>
    @Query("SELECT * FROM deck_outbox WHERE userId = :userId AND workspaceId = :workspaceId AND roomId = :roomId AND messageId = :messageId")
    suspend fun findDeck(userId: String, workspaceId: String, roomId: String, messageId: String): OutgoingDeck?
    @Query("UPDATE deck_outbox SET error = :error WHERE userId = :userId AND workspaceId = :workspaceId AND messageId = :messageId")
    suspend fun setDeckError(userId: String, workspaceId: String, messageId: String, error: String?)
    @Query("DELETE FROM deck_outbox WHERE userId = :userId AND workspaceId = :workspaceId AND messageId = :messageId")
    suspend fun deleteDeck(userId: String, workspaceId: String, messageId: String)
}

@Database(entities = [OutgoingFile::class, OutgoingDeck::class], version = 1, exportSchema = true)
internal abstract class ChatFileOutboxDatabase : RoomDatabase() {
    abstract fun outbox(): ChatFileOutboxDao
    companion object {
        @Volatile private var instance: ChatFileOutboxDatabase? = null
        fun get(context: Context): ChatFileOutboxDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, ChatFileOutboxDatabase::class.java,
                File(context.noBackupFilesDir, "group-chat-files.db").absolutePath).build().also { instance = it }
        }
    }
}
