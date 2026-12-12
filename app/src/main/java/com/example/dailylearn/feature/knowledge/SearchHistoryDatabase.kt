package com.example.dailylearn.feature.knowledge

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "search_history", primaryKeys = ["userId", "workspaceId", "query"])
internal data class SearchHistoryEntry(
    val userId: String,
    val workspaceId: String,
    val query: String,
    val searchedAt: Long,
)

@Dao
internal abstract class SearchHistoryDao {
    @Query("""
        SELECT * FROM search_history WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY searchedAt DESC, query LIMIT 10
    """)
    abstract fun observe(userId: String, workspaceId: String): Flow<List<SearchHistoryEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract suspend fun insert(entry: SearchHistoryEntry)

    @Query("""
        DELETE FROM search_history WHERE userId = :userId AND workspaceId = :workspaceId
        AND query NOT IN (
            SELECT query FROM search_history WHERE userId = :userId AND workspaceId = :workspaceId
            ORDER BY searchedAt DESC, query LIMIT 10
        )
    """)
    protected abstract suspend fun prune(userId: String, workspaceId: String)

    @Transaction
    open suspend fun save(entry: SearchHistoryEntry) {
        insert(entry)
        prune(entry.userId, entry.workspaceId)
    }
}

@Database(entities = [SearchHistoryEntry::class], version = 1)
internal abstract class SearchHistoryDatabase : RoomDatabase() {
    abstract fun history(): SearchHistoryDao

    companion object {
        @Volatile private var instance: SearchHistoryDatabase? = null

        fun get(context: Context): SearchHistoryDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, SearchHistoryDatabase::class.java, "search-history.db"
            ).build().also { instance = it }
        }
    }
}
