package com.example.dailylearn.feature.flashcard.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.example.dailylearn.feature.flashcard.domain.ReviewCompletion
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "study_decks", primaryKeys = ["userId", "workspaceId", "deckId"])
internal data class DeckRow(
    val userId: String,
    val workspaceId: String,
    val deckId: String,
    val title: String,
    val topic: String,
    val content: String,
    val importId: String? = null,
    val importedCount: Int = 0,
)

@Entity(tableName = "study_drafts", primaryKeys = ["userId", "workspaceId", "draftId"])
internal data class DraftRow(
    val userId: String,
    val workspaceId: String,
    val draftId: String,
    val batchId: String,
    val position: Int,
    val origin: String,
    val createdAtMillis: Long,
    val question: String,
    val answer: String,
    val citations: String,
    val approved: Boolean = false,
)

@Entity(tableName = "study_reviews", primaryKeys = ["userId", "workspaceId", "sessionId"])
internal data class CompletionRow(
    val userId: String,
    val workspaceId: String,
    @Embedded val result: ReviewCompletion,
    val delivered: Boolean = false,
)

internal data class ImportedDeck(val deckId: String, val importedCount: Int)

@Dao
internal interface DeckDao {
    @Query("SELECT * FROM study_decks WHERE userId=:uid AND workspaceId=:wid ORDER BY rowid")
    suspend fun decks(uid: String, wid: String): List<DeckRow>

    @Query("SELECT * FROM study_decks WHERE userId=:uid AND workspaceId=:wid AND deckId=:id")
    suspend fun deck(uid: String, wid: String, id: String): DeckRow?

    @Query("SELECT deckId, importedCount FROM study_decks WHERE userId=:uid AND workspaceId=:wid AND importId=:key ORDER BY rowid LIMIT 1")
    suspend fun importedDeck(uid: String, wid: String, key: String): ImportedDeck?

    @Query("DELETE FROM study_decks WHERE userId=:uid AND workspaceId=:wid AND deckId=:id")
    suspend fun delete(uid: String, wid: String, id: String)

    @Query("SELECT COUNT(*) FROM study_decks")
    fun changes(): Flow<Int>

    @Upsert suspend fun save(row: DeckRow)
    @Insert suspend fun insertDraft(row: DraftRow)
    @Upsert suspend fun saveDraft(row: DraftRow)
    @Upsert suspend fun finish(row: CompletionRow)

    @Query("SELECT * FROM study_drafts WHERE userId=:uid AND workspaceId=:wid AND batchId=:id ORDER BY position")
    suspend fun drafts(uid: String, wid: String, id: String): List<DraftRow>

    @Query("SELECT DISTINCT batchId FROM study_drafts WHERE userId=:uid AND workspaceId=:wid AND approved=0")
    suspend fun pendingDrafts(uid: String, wid: String): List<String>

    @Query("SELECT * FROM study_reviews WHERE userId=:uid AND workspaceId=:wid AND delivered=0")
    fun pending(uid: String, wid: String): Flow<List<CompletionRow>>

    @Query("UPDATE study_reviews SET delivered=1 WHERE userId=:uid AND workspaceId=:wid AND sessionId=:id")
    suspend fun delivered(uid: String, wid: String, id: String)
}

@Database(entities = [DeckRow::class, DraftRow::class, CompletionRow::class], version = 1)
internal abstract class DeckDatabase : RoomDatabase() {
    abstract fun dao(): DeckDao
}
