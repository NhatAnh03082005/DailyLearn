package com.example.dailylearn.feature.community.data

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.domain.CommunityDraftValidation
import com.example.dailylearn.feature.community.domain.CommunityPost
import com.example.dailylearn.feature.community.domain.CommunityPostContent
import com.example.dailylearn.feature.community.domain.CommunityPostRepository
import java.io.File

@Entity(tableName = "community_preview_posts", primaryKeys = ["authorId", "requestId"])
internal data class CommunityPreviewPostEntity(
    val authorId: String,
    val requestId: String,
    val postType: String,
    val title: String?,
    val subject: String?,
    val body: String,
    val publishedAtMillis: Long,
)

@Dao
internal interface CommunityPreviewPostDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(post: CommunityPreviewPostEntity)

    @Query("SELECT * FROM community_preview_posts WHERE authorId = :authorId AND requestId = :requestId")
    suspend fun find(authorId: String, requestId: String): CommunityPreviewPostEntity?

    @Query("SELECT * FROM community_preview_posts ORDER BY publishedAtMillis DESC, authorId, requestId")
    suspend fun list(): List<CommunityPreviewPostEntity>
}

@Database(entities = [CommunityPreviewPostEntity::class], version = 1)
internal abstract class CommunityPreviewDatabase : RoomDatabase() {
    abstract fun posts(): CommunityPreviewPostDao

    companion object {
        @Volatile
        private var instance: CommunityPreviewDatabase? = null

        fun get(context: Context): CommunityPreviewDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                CommunityPreviewDatabase::class.java,
                File(context.noBackupFilesDir, "daily-learn-community-preview.db").absolutePath,
            ).build().also { instance = it }
        }
    }
}

/** Local Debug fixture for F-CD01 while P12 is open. No Firebase account or content is used here. */
internal class LocalCommunityPreviewPosts(
    private val dao: CommunityPreviewPostDao,
    private val activeSession: () -> StudySession?,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) : CommunityPostRepository {
    override suspend fun listPosts(session: StudySession): List<CommunityPost> {
        requireActive(session)
        val posts = databaseCall { dao.list() }
        requireActive(session)
        return posts.map { it.toPost() }
    }

    override suspend fun publish(
        session: StudySession,
        requestId: String,
        content: CommunityPostContent,
    ): CommunityPost {
        requireActive(session)
        val normalized = content.normalized()
        if (!CommunityDraftValidation.isValidId(requestId) ||
            !CommunityDraftValidation.isShareableText(normalized.body, normalized.title, normalized.subject)
        ) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        val stored = databaseCall {
            dao.insert(
                CommunityPreviewPostEntity(
                    session.userId, requestId, normalized.type.name, normalized.title, normalized.subject,
                    normalized.body, nowMillis(),
                ),
            )
            dao.find(session.userId, requestId)
        }?.toPost() ?: throw StudyDataException(ErrorCode.UNAVAILABLE)
        requireActive(session)
        if (stored.content != normalized) throw StudyDataException(ErrorCode.CONFLICT)
        return stored
    }

    private fun requireActive(session: StudySession) {
        val active = activeSession()
        if (session.userId.isBlank() || active?.userId != session.userId) {
            throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        }
        if (active.workspaceId != session.workspaceId) throw StudyDataException(ErrorCode.FORBIDDEN)
    }

    private suspend fun <T> databaseCall(action: suspend () -> T): T = try {
        action()
    } catch (_: SQLiteException) {
        throw StudyDataException(ErrorCode.UNAVAILABLE)
    }
}

private fun CommunityPreviewPostEntity.toPost() = CommunityPost(
    authorId,
    requestId,
    CommunityPostContent(CommunityDraft.PostType.valueOf(postType), body, title, subject),
    publishedAtMillis,
)
