package com.example.dailylearn.feature.groupchat.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import java.io.File
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chat_outbox", primaryKeys = ["userId", "workspaceId", "messageId"])
internal data class OutgoingText(
    val userId: String,
    val workspaceId: String,
    val messageId: String,
    val roomId: String,
    val text: String,
    val createdAtMillis: Long,
    val error: String? = null,
)

@Dao
internal interface ChatOutboxDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(message: OutgoingText)

    @Query("SELECT * FROM chat_outbox WHERE userId = :userId AND workspaceId = :workspaceId AND roomId = :roomId ORDER BY createdAtMillis, messageId")
    fun observe(userId: String, workspaceId: String, roomId: String): Flow<List<OutgoingText>>

    @Query("SELECT * FROM chat_outbox WHERE userId = :userId AND workspaceId = :workspaceId ORDER BY createdAtMillis, messageId")
    suspend fun all(userId: String, workspaceId: String): List<OutgoingText>

    @Query("SELECT * FROM chat_outbox WHERE userId = :userId AND workspaceId = :workspaceId AND roomId = :roomId AND messageId = :messageId")
    suspend fun find(userId: String, workspaceId: String, roomId: String, messageId: String): OutgoingText?

    @Query("UPDATE chat_outbox SET error = :error WHERE userId = :userId AND workspaceId = :workspaceId AND messageId = :messageId")
    suspend fun setError(userId: String, workspaceId: String, messageId: String, error: String?)

    @Query("DELETE FROM chat_outbox WHERE userId = :userId AND workspaceId = :workspaceId AND messageId = :messageId")
    suspend fun delete(userId: String, workspaceId: String, messageId: String)
}

@Database(entities = [OutgoingText::class], version = 1, exportSchema = true)
internal abstract class ChatOutboxDatabase : RoomDatabase() {
    abstract fun outbox(): ChatOutboxDao

    companion object {
        @Volatile private var instance: ChatOutboxDatabase? = null
        fun get(context: Context): ChatOutboxDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, ChatOutboxDatabase::class.java,
                File(context.noBackupFilesDir, "group-chat-outbox.db").absolutePath).build().also { instance = it }
        }
    }
}
