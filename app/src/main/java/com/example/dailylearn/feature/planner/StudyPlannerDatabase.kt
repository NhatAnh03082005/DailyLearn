package com.example.dailylearn.feature.planner

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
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
    @ColumnInfo(defaultValue = "1") val priority: Int = 1,
    @ColumnInfo(defaultValue = "30") val durationMinutes: Int = 30,
    val deadlineUtcMillis: Long? = null,
    @ColumnInfo(defaultValue = "0") val reminderEnabled: Boolean = false,
    val remindedDateUtcMillis: Long? = null,
)

@Dao
internal abstract class StudyTaskDao {
    @Query(
        """
        SELECT * FROM study_tasks
        WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY completed, scheduledDateUtcMillis, priority DESC, id DESC
        """
    )
    abstract fun observeTasks(userId: String, workspaceId: String): Flow<List<StudyTask>>

    @Query("SELECT * FROM study_tasks WHERE reminderEnabled = 1 AND completed = 0")
    abstract suspend fun pendingReminders(): List<StudyTask>

    @Insert
    abstract suspend fun insert(task: StudyTask): Long

    @Query("""
        UPDATE study_tasks SET scheduledDateUtcMillis = :date
        WHERE id = :taskId AND userId = :userId AND workspaceId = :workspaceId AND completed = 0
        AND (deadlineUtcMillis IS NULL OR :date <= deadlineUtcMillis)
    """)
    abstract suspend fun reschedule(taskId: Long, userId: String, workspaceId: String, date: Long): Int

    @Query("SELECT * FROM study_tasks WHERE id = :taskId AND userId = :userId AND workspaceId = :workspaceId")
    protected abstract suspend fun findTask(taskId: Long, userId: String, workspaceId: String): StudyTask?

    @Query("SELECT * FROM study_tasks WHERE id = :taskId AND userId = :userId AND workspaceId = :workspaceId")
    abstract suspend fun getTask(taskId: Long, userId: String, workspaceId: String): StudyTask?

    @Query("""
        UPDATE study_tasks SET reminderEnabled = :enabled
        WHERE id = :taskId AND userId = :userId AND workspaceId = :workspaceId AND completed = 0
    """)
    abstract suspend fun setReminder(taskId: Long, userId: String, workspaceId: String, enabled: Boolean): Int

    @Query("""
        UPDATE study_tasks SET remindedDateUtcMillis = :date
        WHERE id = :taskId AND userId = :userId AND workspaceId = :workspaceId
        AND scheduledDateUtcMillis = :date AND reminderEnabled = 1 AND completed = 0
    """)
    abstract suspend fun markReminded(taskId: Long, userId: String, workspaceId: String, date: Long): Int

    @Query(
        """
        UPDATE study_tasks SET completed = 1
        WHERE id = :taskId AND userId = :userId AND workspaceId = :workspaceId AND completed = 0
        """
    )
    protected abstract suspend fun setCompleted(taskId: Long, userId: String, workspaceId: String): Int

    @Insert
    protected abstract suspend fun insertEvent(event: PlannerCompletionEvent)

    @Query("""
        SELECT * FROM planner_completion_events
        WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY occurredAt, eventId
    """)
    abstract fun observeEvents(userId: String, workspaceId: String): Flow<List<PlannerCompletionEvent>>

    @Transaction
    open suspend fun markComplete(taskId: Long, userId: String, workspaceId: String): Int {
        val task = findTask(taskId, userId, workspaceId) ?: return 0
        if (setCompleted(taskId, userId, workspaceId) == 0) return 0
        val timestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        insertEvent(
            PlannerCompletionEvent(
                eventId = UUID.randomUUID().toString(),
                userId = userId,
                workspaceId = workspaceId,
                taskId = task.id,
                featureId = "F09",
                occurredAt = timestamp,
                topic = task.title,
            )
        )
        return 1
    }
}

@Entity(
    tableName = "planner_completion_events",
    indices = [Index(value = ["userId", "workspaceId"]), Index(value = ["taskId"], unique = true)],
)
internal data class PlannerCompletionEvent(
    @PrimaryKey val eventId: String,
    val userId: String,
    val workspaceId: String,
    val taskId: Long,
    val featureId: String,
    val occurredAt: String,
    val topic: String,
)

@Database(entities = [StudyTask::class, PlannerCompletionEvent::class], version = 4)
internal abstract class StudyPlannerDatabase : RoomDatabase() {
    abstract fun tasks(): StudyTaskDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS planner_completion_events (
                        eventId TEXT NOT NULL, userId TEXT NOT NULL, workspaceId TEXT NOT NULL,
                        taskId INTEGER NOT NULL, featureId TEXT NOT NULL, occurredAt TEXT NOT NULL,
                        topic TEXT NOT NULL, PRIMARY KEY(eventId)
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_planner_completion_events_userId_workspaceId ON planner_completion_events (userId, workspaceId)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_planner_completion_events_taskId ON planner_completion_events (taskId)")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE study_tasks ADD COLUMN priority INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE study_tasks ADD COLUMN durationMinutes INTEGER NOT NULL DEFAULT 30")
                db.execSQL("ALTER TABLE study_tasks ADD COLUMN deadlineUtcMillis INTEGER")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE study_tasks ADD COLUMN reminderEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE study_tasks ADD COLUMN remindedDateUtcMillis INTEGER")
            }
        }
        @Volatile private var instance: StudyPlannerDatabase? = null

        fun get(context: Context): StudyPlannerDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, StudyPlannerDatabase::class.java, "study-planner.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4).build().also { instance = it }
        }
    }
}
