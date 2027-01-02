package com.example.dailylearn.feature.practice.data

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
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.practice.domain.Attempt
import com.example.dailylearn.feature.practice.domain.AttemptStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "attempts", primaryKeys = ["userId", "workspaceId", "id"])
internal data class AttemptRow(
    val userId: String,
    val workspaceId: String,
    val id: String,
    val snapshot: String,
    val startedAtMillis: Long,
    val remainingMillis: Long?,
    val position: Int,
    val answers: String,
    val flags: String,
    val submittedAtMillis: Long?,
    val timeZoneId: String?,
    val pending: Boolean,
) {
    fun decode(): Attempt {
        val selected = JSONObject(answers)
        val marked = JSONArray(flags)
        return Attempt(
            id, ExamJson.decode(snapshot), startedAtMillis, remainingMillis, position,
            selected.keys().asSequence().associateWith { selected.getString(it) },
            (0 until marked.length()).mapTo(mutableSetOf()) { marked.getString(it) },
            submittedAtMillis, timeZoneId,
        )
    }
}

@Dao
internal abstract class AttemptDao {
    @Query(
        """SELECT * FROM attempts WHERE userId=:user AND workspaceId=:workspace
            ORDER BY COALESCE(submittedAtMillis, startedAtMillis) DESC""",
    )
    abstract suspend fun history(user: String, workspace: String): List<AttemptRow>

    @Query("SELECT * FROM attempts WHERE userId=:user AND workspaceId=:workspace AND pending=1")
    abstract fun pending(user: String, workspace: String): Flow<List<AttemptRow>>

    @Query("UPDATE attempts SET pending=0 WHERE userId=:user AND workspaceId=:workspace AND id=:id")
    abstract suspend fun acknowledge(user: String, workspace: String, id: String)

    @Query("SELECT COUNT(*) FROM attempts")
    abstract fun changes(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insert(row: AttemptRow): Long

    @Query(
        """UPDATE attempts SET remainingMillis=:remaining, position=:position, answers=:answers, flags=:flags,
            submittedAtMillis=:submitted, timeZoneId=:zone, pending=:pending
            WHERE userId=:user AND workspaceId=:workspace AND id=:id AND submittedAtMillis IS NULL""",
    )
    abstract suspend fun updateDraft(
        user: String,
        workspace: String,
        id: String,
        remaining: Long?,
        position: Int,
        answers: String,
        flags: String,
        submitted: Long?,
        zone: String?,
        pending: Boolean,
    )

    @Transaction
    open suspend fun save(row: AttemptRow) {
        if (insert(row) == -1L) {
            updateDraft(
                row.userId, row.workspaceId, row.id, row.remainingMillis, row.position,
                row.answers, row.flags, row.submittedAtMillis, row.timeZoneId, row.pending,
            )
        }
    }
}

@Database(entities = [AttemptRow::class], version = 1)
internal abstract class AttemptDatabase : RoomDatabase() {
    abstract fun attempts(): AttemptDao
}

internal class RoomAttemptStore(private val dao: AttemptDao) : AttemptStore {
    override suspend fun history(session: StudySession) = withContext(Dispatchers.IO) {
        dao.history(session.userId, session.workspaceId).map(AttemptRow::decode)
    }

    override suspend fun save(session: StudySession, attempt: Attempt) = withContext(Dispatchers.IO) {
        dao.save(
            AttemptRow(
                session.userId, session.workspaceId, attempt.id, ExamJson.encode(attempt.exam),
                attempt.startedAtMillis, attempt.remainingMillis, attempt.index,
                JSONObject(attempt.answers).toString(), JSONArray(attempt.flags).toString(),
                attempt.submittedAtMillis, attempt.timeZoneId, attempt.submitted && attempt.answers.isNotEmpty(),
            ),
        )
    }

    override fun pending(session: StudySession) = dao.pending(session.userId, session.workspaceId)
        .map { rows -> rows.map(AttemptRow::decode) }
        .flowOn(Dispatchers.IO)

    override suspend fun acknowledge(session: StudySession, id: String) =
        dao.acknowledge(session.userId, session.workspaceId, id)
}

private var database: AttemptDatabase? = null
private var instance: AttemptStore? = null

@Synchronized
internal fun attemptDatabase(context: Context): AttemptDatabase = database ?: Room.databaseBuilder(
    context.applicationContext, AttemptDatabase::class.java,
    File(context.noBackupFilesDir, "practice-attempts.db").absolutePath,
).build().also { database = it }

@Synchronized
internal fun attemptStore(context: Context): AttemptStore = instance ?: RoomAttemptStore(
    attemptDatabase(context).attempts(),
).also { instance = it }
