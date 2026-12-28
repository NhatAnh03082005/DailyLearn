package com.example.dailylearn.feature.community.data

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.domain.CommunityDraftValidation
import java.io.File

@Entity(tableName = "community_drafts", primaryKeys = ["userId", "workspaceId", "draftId"])
internal data class CommunityDraftEntity(
    val userId: String,
    val workspaceId: String,
    val draftId: String,
    val origin: String,
    val postType: String,
    val body: String,
    val createdAtMillis: Long,
    val title: String?,
    val subject: String?,
)

@Dao
internal interface CommunityDraftDao {
    @Upsert
    suspend fun upsert(draft: CommunityDraftEntity)

    @Query("SELECT * FROM community_drafts WHERE userId = :userId AND workspaceId = :workspaceId AND draftId = :draftId")
    suspend fun find(userId: String, workspaceId: String, draftId: String): CommunityDraftEntity?
}

@Database(entities = [CommunityDraftEntity::class], version = 1)
internal abstract class CommunityDraftDatabase : RoomDatabase() {
    abstract fun drafts(): CommunityDraftDao

    companion object {
        @Volatile
        private var database: CommunityDraftDatabase? = null

        fun get(context: Context): CommunityDraftDatabase = database ?: synchronized(this) {
            database ?: Room.databaseBuilder(
                context.applicationContext,
                CommunityDraftDatabase::class.java,
                File(context.noBackupFilesDir, "daily-learn-community-drafts.db").absolutePath,
            ).build().also { database = it }
        }
    }
}

internal class LocalCommunityDraftInbox(
    private val dao: CommunityDraftDao,
    private val signedInUserId: () -> String?,
) : CommunityDraftInbox {
    override suspend fun submit(session: StudySession, draft: CommunityDraft): String {
        requireOwner(session)
        if (!CommunityDraftValidation.isShareable(draft)) throw StudyDataException(ErrorCode.INVALID_INPUT)
        databaseCall { dao.upsert(draft.toEntity(session)) }
        return draft.draftId
    }

    override suspend fun get(session: StudySession, draftId: String): CommunityDraft? {
        requireOwner(session)
        if (!CommunityDraftValidation.isValidId(draftId)) throw StudyDataException(ErrorCode.INVALID_INPUT)
        val draft = databaseCall { dao.find(session.userId, session.workspaceId, draftId) }
        requireOwner(session)
        return draft?.toDraft()
    }

    private fun requireOwner(session: StudySession) {
        if (session.userId.isBlank() || session.userId != signedInUserId()) {
            throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        }
    }

    private suspend fun <T> databaseCall(action: suspend () -> T): T = try {
        action()
    } catch (_: SQLiteException) {
        throw StudyDataException(ErrorCode.UNAVAILABLE)
    }
}

private fun CommunityDraft.toEntity(session: StudySession) = CommunityDraftEntity(
    session.userId, session.workspaceId, draftId, origin.name, postType.name, body, createdAtMillis, title, subject,
)

private fun CommunityDraftEntity.toDraft() = CommunityDraft(
    draftId, CommunityDraft.Origin.valueOf(origin), CommunityDraft.PostType.valueOf(postType),
    body, createdAtMillis, title, subject,
)
