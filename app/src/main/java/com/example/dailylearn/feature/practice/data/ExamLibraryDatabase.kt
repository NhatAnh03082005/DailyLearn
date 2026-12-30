package com.example.dailylearn.feature.practice.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import java.io.File

@Entity(tableName = "saved_exams", primaryKeys = ["userId", "workspaceId", "examId", "version"])
internal data class SavedExamEntity(
    val userId: String,
    val workspaceId: String,
    val examId: String,
    val version: Int,
    val savedAtMillis: Long,
    val snapshot: String,
)

@Dao
internal interface SavedExamDao {
    @Upsert
    suspend fun save(entity: SavedExamEntity)

    @Query("SELECT snapshot FROM saved_exams WHERE userId = :user AND workspaceId = :space ORDER BY savedAtMillis DESC")
    suspend fun saved(user: String, space: String): List<String>

    @Query("DELETE FROM saved_exams WHERE userId = :user AND workspaceId = :space AND examId = :id AND version = :version")
    suspend fun remove(user: String, space: String, id: String, version: Int)
}

@Database(entities = [SavedExamEntity::class], version = 1)
internal abstract class ExamLibraryDatabase : RoomDatabase() {
    abstract fun exams(): SavedExamDao

    companion object {
        private var instance: ExamLibraryDatabase? = null

        @Synchronized
        fun get(context: Context): ExamLibraryDatabase =
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                ExamLibraryDatabase::class.java,
                File(context.noBackupFilesDir, "exam-library.db").absolutePath,
            ).build().also { instance = it }
    }
}
