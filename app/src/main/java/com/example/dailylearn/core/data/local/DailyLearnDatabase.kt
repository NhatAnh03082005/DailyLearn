package com.example.dailylearn.core.data.local

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.dailylearn.feature.flashcard.data.FlashcardDao
import com.example.dailylearn.feature.flashcard.data.FlashcardDeckEntity
import com.example.dailylearn.feature.flashcard.data.FlashcardEntity
import com.example.dailylearn.feature.flashcard.data.ReviewProgressDao
import com.example.dailylearn.feature.flashcard.data.ReviewProgressEntity

@Database(
    entities = [
        FlashcardDeckEntity::class,
        FlashcardEntity::class,
        ReviewProgressEntity::class,
        LearningEventEntity::class,
    ],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
internal abstract class DailyLearnDatabase : RoomDatabase() {
    abstract fun flashcardDao(): FlashcardDao
    abstract fun reviewProgressDao(): ReviewProgressDao
    abstract fun learningEventDao(): LearningEventDao

    companion object {
        @Volatile
        private var instance: DailyLearnDatabase? = null

        fun get(context: Context): DailyLearnDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, DailyLearnDatabase::class.java, "dailylearn.db"
            ).build().also { instance = it }
        }
    }
}
