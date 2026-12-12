package com.example.dailylearn.feature.flashcard.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Query
import androidx.room.Upsert
import com.example.dailylearn.feature.flashcard.ReviewRating
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "flashcard_review_progress",
    primaryKeys = ["userId", "workspaceId", "deckId", "cardId"],
    foreignKeys = [
        ForeignKey(
            entity = FlashcardEntity::class,
            parentColumns = ["userId", "workspaceId", "deckId", "cardId"],
            childColumns = ["userId", "workspaceId", "deckId", "cardId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
)
internal data class ReviewProgressEntity(
    val userId: String,
    val workspaceId: String,
    val deckId: String,
    val cardId: String,
    val rating: ReviewRating,
    val reviewedAtMillis: Long,
    val nextReviewAtMillis: Long,
)

@Dao
internal interface ReviewProgressDao {
    @Query(
        """
        SELECT * FROM flashcard_review_progress
        WHERE userId = :userId AND workspaceId = :workspaceId AND deckId = :deckId
        """
    )
    fun observeProgress(userId: String, workspaceId: String, deckId: String): Flow<List<ReviewProgressEntity>>

    @Upsert
    suspend fun upsert(progress: ReviewProgressEntity)
}
