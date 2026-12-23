package com.example.dailylearn.feature.quiz

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "quiz_packs",
    primaryKeys = ["userId", "workspaceId", "packId"],
)
internal data class QuizPackEntity(
    val userId: String,
    val workspaceId: String,
    val packId: String,
    val version: Int,
    val title: String,
    val subject: String,
    val sourceTitle: String,
    val sourceUrl: String,
    val license: String,
    val questionsJson: String,
    val importedAtMillis: Long,
) {
    fun toDomain() = ApprovedQuizPack(
        packId = packId,
        version = version,
        title = title,
        subject = subject,
        sourceTitle = sourceTitle,
        sourceUrl = sourceUrl,
        license = license,
        questions = QuizPackLoader.decodeQuestions(questionsJson),
    )
}

@Entity(
    tableName = "approved_quiz_attempts",
    primaryKeys = ["attemptId"],
    indices = [Index(value = ["userId", "workspaceId", "submittedAtMillis"])],
)
internal data class ApprovedQuizAttemptEntity(
    val attemptId: String,
    val userId: String,
    val workspaceId: String,
    val packId: String,
    val packVersion: Int,
    val topicFilter: String?,
    val snapshotQuestionsJson: String,
    val answersJson: String,
    val correctCount: Int,
    val answeredCount: Int,
    val totalCount: Int,
    val submittedAtMillis: Long,
) {
    fun toDomain() = ApprovedQuizAttempt(
        attemptId = attemptId,
        packId = packId,
        packVersion = packVersion,
        topicFilter = topicFilter,
        questions = QuizPackLoader.decodeQuestions(snapshotQuestionsJson),
        answers = QuizPackLoader.decodeAnswers(answersJson),
        correctCount = correctCount,
        answeredCount = answeredCount,
        totalCount = totalCount,
        submittedAtMillis = submittedAtMillis,
    )
}

@Entity(
    tableName = "mistake_entries",
    primaryKeys = ["userId", "workspaceId", "questionId"],
    indices = [Index(value = ["userId", "workspaceId", "resolved", "updatedAtMillis"])],
)
internal data class MistakeEntryEntity(
    val userId: String,
    val workspaceId: String,
    val questionId: String,
    val packId: String,
    val packVersion: Int,
    val questionJson: String,
    val lastSelectedOptionId: String?,
    val wrongCount: Int,
    val resolved: Boolean,
    val updatedAtMillis: Long,
) {
    fun toDomain() = MistakeEntry(
        questionId = questionId,
        packId = packId,
        packVersion = packVersion,
        question = QuizPackLoader.decodeQuestion(questionJson),
        lastSelectedOptionId = lastSelectedOptionId,
        wrongCount = wrongCount,
        resolved = resolved,
        updatedAtMillis = updatedAtMillis,
    )
}

@Dao
internal abstract class QuizPackDao {
    @Query("SELECT * FROM quiz_packs WHERE userId = :userId AND workspaceId = :workspaceId ORDER BY title ASC")
    abstract fun observePacks(userId: String, workspaceId: String): Flow<List<QuizPackEntity>>

    @Query("SELECT version FROM quiz_packs WHERE userId = :userId AND workspaceId = :workspaceId AND packId = :packId")
    abstract suspend fun getPackVersion(userId: String, workspaceId: String, packId: String): Int?

    @Upsert
    abstract suspend fun upsertPack(entity: QuizPackEntity)

    @Query(
        """
        SELECT * FROM approved_quiz_attempts
        WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY submittedAtMillis DESC, attemptId DESC
        """
    )
    abstract fun observeAttempts(userId: String, workspaceId: String): Flow<List<ApprovedQuizAttemptEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertAttempt(entity: ApprovedQuizAttemptEntity): Long

    @Query(
        """
        SELECT * FROM mistake_entries
        WHERE userId = :userId AND workspaceId = :workspaceId
        ORDER BY resolved ASC, updatedAtMillis DESC, questionId ASC
        """
    )
    abstract fun observeMistakes(userId: String, workspaceId: String): Flow<List<MistakeEntryEntity>>

    @Query(
        """
        SELECT * FROM mistake_entries
        WHERE userId = :userId AND workspaceId = :workspaceId AND questionId = :questionId
        """
    )
    protected abstract suspend fun findMistake(
        userId: String,
        workspaceId: String,
        questionId: String,
    ): MistakeEntryEntity?

    @Upsert
    protected abstract suspend fun upsertMistake(entity: MistakeEntryEntity)

    @Transaction
    open suspend fun recordSubmission(
        attempt: ApprovedQuizAttemptEntity,
        questions: List<ApprovedQuestion>,
        records: List<QuizAnswerRecord>,
    ) {
        if (insertAttempt(attempt) == -1L) return
        val questionById = questions.associateBy(ApprovedQuestion::questionId)
        for (record in records) {
            val question = questionById[record.questionId] ?: continue
            val existing = findMistake(attempt.userId, attempt.workspaceId, record.questionId)
            if (!record.isCorrect) {
                upsertMistake(
                    MistakeEntryEntity(
                        userId = attempt.userId,
                        workspaceId = attempt.workspaceId,
                        questionId = record.questionId,
                        packId = attempt.packId,
                        packVersion = attempt.packVersion,
                        questionJson = QuizPackLoader.encodeQuestion(question).toString(),
                        lastSelectedOptionId = record.selectedOptionId,
                        wrongCount = (existing?.wrongCount ?: 0) + 1,
                        resolved = false,
                        updatedAtMillis = attempt.submittedAtMillis,
                    )
                )
            } else if (existing != null && !existing.resolved) {
                upsertMistake(
                    existing.copy(
                        lastSelectedOptionId = record.selectedOptionId,
                        resolved = true,
                        updatedAtMillis = attempt.submittedAtMillis,
                    )
                )
            }
        }
    }
}

@Database(
    entities = [
        QuizPackEntity::class,
        ApprovedQuizAttemptEntity::class,
        MistakeEntryEntity::class,
    ],
    version = 1,
)
internal abstract class QuizPackDatabase : RoomDatabase() {
    abstract fun quizPacks(): QuizPackDao

    companion object {
        @Volatile
        private var instance: QuizPackDatabase? = null

        fun get(context: Context): QuizPackDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                QuizPackDatabase::class.java,
                "quiz-packs.db",
            ).build().also { instance = it }
        }
    }
}
