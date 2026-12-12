package com.example.dailylearn.feature.planner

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "study_tasks", indices = [Index(value = ["userId", "workspaceId"])])
internal data class StudyTask(
    val userId: String,
    val workspaceId: String,
    val title: String,
    // Calendar day represented as midnight UTC, independent of the device time zone.
    val scheduledDateUtcMillis: Long,
    val completed: Boolean = false,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)

@Dao
internal interface StudyTaskDao {
    @Query(
        """
        SELECT * FROM study_tasks
        WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY completed, scheduledDateUtcMillis, id DESC
        """
    )
    fun observeTasks(userId: String, workspaceId: String): Flow<List<StudyTask>>

    @Insert
    suspend fun insert(task: StudyTask): Long

    @Query(
        """
        UPDATE study_tasks SET completed = 1
        WHERE id = :taskId AND userId = :userId AND workspaceId = :workspaceId
        """
    )
    suspend fun markComplete(taskId: Long, userId: String, workspaceId: String): Int
}

@Database(entities = [StudyTask::class], version = 1)
internal abstract class StudyPlannerDatabase : RoomDatabase() {
    abstract fun tasks(): StudyTaskDao

    companion object {
        @Volatile private var instance: StudyPlannerDatabase? = null

        fun get(context: Context): StudyPlannerDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, StudyPlannerDatabase::class.java, "study-planner.db"
            ).build().also { instance = it }
        }
    }
}
