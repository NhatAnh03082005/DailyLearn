package com.example.dailylearn.feature.streak

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "study_days",
    primaryKeys = ["profileId", "localDateIso"],
)
internal data class StudyDayEntity(
    val profileId: String,
    val localDateIso: String,
    val sourceFeature: String,
    val recordedAtMillis: Long,
)

@Dao
internal interface StudyDayDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun recordDay(entity: StudyDayEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun recordDays(entities: List<StudyDayEntity>)

    @Query(
        """
        SELECT localDateIso FROM study_days
        WHERE profileId = :profileId
        ORDER BY localDateIso DESC
        """
    )
    fun observeDates(profileId: String): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM study_days WHERE profileId = :profileId")
    suspend fun countDays(profileId: String): Int
}

@Database(entities = [StudyDayEntity::class], version = 1)
internal abstract class StudyStreakDatabase : RoomDatabase() {
    abstract fun studyDays(): StudyDayDao

    companion object {
        @Volatile
        private var instance: StudyStreakDatabase? = null

        fun get(context: Context): StudyStreakDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                StudyStreakDatabase::class.java,
                "study-streak.db",
            ).build().also { instance = it }
        }
    }
}
