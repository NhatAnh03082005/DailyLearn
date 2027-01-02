package com.example.dailylearn.feature.journey.data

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

@Entity(primaryKeys = ["userId", "eventId"])
internal data class RecordedActivity(
    val userId: String, val eventId: String, val workspaceId: String, val sessionId: String,
    val activityType: String, val localDate: String, val timeZoneId: String,
    val completedAt: String, val topic: String,
)

@Entity(primaryKeys = ["userId", "localDate"])
internal data class StudyDay(val userId: String, val localDate: String)

@Dao
internal abstract class StudyJourneyDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertActivity(activity: RecordedActivity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertDay(day: StudyDay): Long

    @Transaction
    open suspend fun record(activity: RecordedActivity, checkProfile: () -> Unit): Boolean {
        checkProfile()
        val inserted = insertActivity(activity) != -1L
        if (inserted) insertDay(StudyDay(activity.userId, activity.localDate))
        checkProfile()
        return inserted
    }

    @Query("SELECT * FROM RecordedActivity WHERE userId = :userId")
    abstract suspend fun activities(userId: String): List<RecordedActivity>

    @Query("SELECT COUNT(*) FROM RecordedActivity")
    abstract fun changes(): Flow<Int>

    @Query("SELECT localDate FROM StudyDay WHERE userId = :userId ORDER BY localDate DESC")
    abstract fun observeDates(userId: String): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM StudyDay WHERE userId = :userId AND localDate = :date)")
    abstract fun hasStudyDay(userId: String, date: String): Boolean

    @Query("SELECT * FROM RecordedActivity WHERE userId = :userId AND localDate = :date ORDER BY completedAt")
    abstract fun observeActivities(userId: String, date: String): Flow<List<RecordedActivity>>
}

@Database(entities = [RecordedActivity::class, StudyDay::class], version = 1)
internal abstract class StudyJourneyDatabase : RoomDatabase() {
    abstract fun journey(): StudyJourneyDao

    companion object {
        @Volatile private var instance: StudyJourneyDatabase? = null
        fun get(context: Context): StudyJourneyDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, StudyJourneyDatabase::class.java,
                "study-journey.db").build().also { instance = it }
        }
    }
}
