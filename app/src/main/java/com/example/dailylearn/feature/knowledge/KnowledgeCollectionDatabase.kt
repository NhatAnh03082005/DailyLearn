package com.example.dailylearn.feature.knowledge

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.dailylearn.core.model.Citation
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "knowledge_notes", indices = [Index(value = ["userId", "workspaceId"])])
internal data class KnowledgeNote(
    @PrimaryKey val id: String,
    val userId: String,
    val workspaceId: String,
    val documentId: String,
    val documentVersion: Int,
    val pageNumber: Int,
    val chunkId: String,
    val excerpt: String,
    val note: String,
    val createdAtMillis: Long,
) {
    fun citation() = Citation(documentId, documentVersion, pageNumber, chunkId, excerpt)
}

@Dao
internal interface KnowledgeCollectionDao {
    @Query("""
        SELECT * FROM knowledge_notes WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY createdAtMillis DESC, id DESC
    """)
    fun observe(userId: String, workspaceId: String): Flow<List<KnowledgeNote>>

    @Insert
    suspend fun insert(note: KnowledgeNote)

    @Query("""
        UPDATE knowledge_notes SET note = :note
        WHERE id = :id AND userId = :userId AND workspaceId = :workspaceId
    """)
    suspend fun updateNote(id: String, userId: String, workspaceId: String, note: String): Int

    @Query("DELETE FROM knowledge_notes WHERE id = :id AND userId = :userId AND workspaceId = :workspaceId")
    suspend fun delete(id: String, userId: String, workspaceId: String): Int
}

@Database(entities = [KnowledgeNote::class], version = 1)
internal abstract class KnowledgeCollectionDatabase : RoomDatabase() {
    abstract fun notes(): KnowledgeCollectionDao

    companion object {
        @Volatile private var instance: KnowledgeCollectionDatabase? = null

        fun get(context: Context): KnowledgeCollectionDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, KnowledgeCollectionDatabase::class.java, "knowledge-collection.db"
            ).build().also { instance = it }
        }
    }
}
