package com.example.dailylearn.core.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.dailylearn.core.model.LearningEvent
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "learning_events",
    indices = [Index(value = ["userId", "workspaceId", "occurredAt"])],
)
internal data class LearningEventEntity(
    @PrimaryKey val eventId: String,
    val userId: String,
    val workspaceId: String,
    val featureId: String,
    val occurredAt: String,
    val topic: String,
)

@Dao
internal interface LearningEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: LearningEventEntity): Long

    @Query(
        """
        SELECT eventId, workspaceId, featureId, occurredAt, topic
        FROM learning_events
        WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY occurredAt, eventId
        """
    )
    fun observeEvents(userId: String, workspaceId: String): Flow<List<LearningEvent>>
}
