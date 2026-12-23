package com.example.dailylearn.feature.community

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.UUID

@Entity(
    tableName = "community_posts",
    indices = [Index(value = ["subject", "createdAtMillis"])],
)
internal data class CommunityPostEntity(
    @PrimaryKey val id: String,
    val subject: String,
    val title: String,
    val body: String,
    val authorId: String,
    val authorName: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val isResolved: Boolean,
)

@Entity(
    tableName = "community_comments",
    indices = [Index(value = ["postId", "createdAtMillis"])],
)
internal data class CommunityCommentEntity(
    @PrimaryKey val id: String,
    val postId: String,
    val authorId: String,
    val authorName: String,
    val body: String,
    val createdAtMillis: Long,
)

@Entity(
    tableName = "community_likes",
    primaryKeys = ["postId", "userId"],
)
internal data class CommunityLikeEntity(
    val postId: String,
    val userId: String,
    val createdAtMillis: Long,
)

@Entity(
    tableName = "community_reports",
    primaryKeys = ["targetId", "reporterId"],
)
internal data class CommunityReportEntity(
    val targetId: String,
    val reporterId: String,
    val targetType: String,
    val reason: String,
    val createdAtMillis: Long,
)

@Dao
internal abstract class CommunityDao {
    @Query("SELECT * FROM community_posts ORDER BY createdAtMillis DESC, id DESC")
    abstract fun observeAllPosts(): Flow<List<CommunityPostEntity>>

    @Query("SELECT * FROM community_posts WHERE id = :postId")
    abstract fun observePost(postId: String): Flow<CommunityPostEntity?>

    @Query("SELECT * FROM community_posts WHERE id = :postId")
    abstract suspend fun findPost(postId: String): CommunityPostEntity?

    @Query("SELECT COUNT(*) FROM community_posts")
    abstract suspend fun postCount(): Int

    @Upsert
    abstract suspend fun upsertPost(entity: CommunityPostEntity)

    @Query("DELETE FROM community_comments WHERE postId = :postId")
    protected abstract suspend fun deleteCommentsForPost(postId: String)

    @Query("DELETE FROM community_likes WHERE postId = :postId")
    protected abstract suspend fun deleteLikesForPost(postId: String)

    @Query("DELETE FROM community_posts WHERE id = :postId")
    protected abstract suspend fun deletePostRow(postId: String)

    @Transaction
    open suspend fun deletePostCascade(postId: String) {
        deleteCommentsForPost(postId)
        deleteLikesForPost(postId)
        deletePostRow(postId)
    }

    @Query("SELECT * FROM community_comments ORDER BY createdAtMillis ASC, id ASC")
    abstract fun observeAllComments(): Flow<List<CommunityCommentEntity>>

    @Query("SELECT * FROM community_comments WHERE postId = :postId ORDER BY createdAtMillis ASC, id ASC")
    abstract fun observeCommentsForPost(postId: String): Flow<List<CommunityCommentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertComment(entity: CommunityCommentEntity)

    @Query("SELECT * FROM community_likes")
    abstract fun observeAllLikes(): Flow<List<CommunityLikeEntity>>

    @Query("SELECT COUNT(*) FROM community_likes WHERE postId = :postId AND userId = :userId")
    protected abstract suspend fun hasLike(postId: String, userId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertLike(entity: CommunityLikeEntity): Long

    @Query("DELETE FROM community_likes WHERE postId = :postId AND userId = :userId")
    protected abstract suspend fun removeLike(postId: String, userId: String)

    @Transaction
    open suspend fun toggleLike(postId: String, userId: String, nowMillis: Long): Boolean {
        return if (hasLike(postId, userId) > 0) {
            removeLike(postId, userId)
            false
        } else {
            insertLike(CommunityLikeEntity(postId, userId, nowMillis))
            true
        }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertReport(entity: CommunityReportEntity)
}

@Database(
    entities = [
        CommunityPostEntity::class,
        CommunityCommentEntity::class,
        CommunityLikeEntity::class,
        CommunityReportEntity::class,
    ],
    version = 1,
)
internal abstract class CommunityDatabase : RoomDatabase() {
    abstract fun community(): CommunityDao

    companion object {
        @Volatile
        private var instance: CommunityDatabase? = null

        fun get(context: Context): CommunityDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                CommunityDatabase::class.java,
                "community.db",
            ).build().also { instance = it }
        }
    }
}

internal class LocalCommunityRepository(
    private val dao: CommunityDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : CommunityRepository {

    suspend fun seedStarterPostsIfEmpty() {
        if (dao.postCount() > 0) return
        val baseTime = clock() - 3_600_000L
        dao.upsertPost(
            CommunityPostEntity(
                id = "seed-deriv-1",
                subject = CommunitySubjects.DERIVATIVES,
                title = "Làm sao nhớ nhanh đạo hàm của 1/x và √x?",
                body = "Mình hay nhầm dấu khi tính đạo hàm của 1/x. Mọi người có mẹo đổi sang số mũ để dùng quy tắc lũy thừa không?",
                authorId = "seed-student-a",
                authorName = "Minh Anh",
                createdAtMillis = baseTime,
                updatedAtMillis = baseTime,
                isResolved = true,
            )
        )
        dao.insertComment(
            CommunityCommentEntity(
                id = "seed-comment-1",
                postId = "seed-deriv-1",
                authorId = "seed-student-b",
                authorName = "Quốc Bảo",
                body = "Cứ viết 1/x = x^(-1) rồi hạ -1 xuống: -1 * x^(-2) = -1/x². Với √x thì viết x^(1/2) là ra ngay 1/(2√x).",
                createdAtMillis = baseTime + 600_000L,
            )
        )
        dao.upsertPost(
            CommunityPostEntity(
                id = "seed-deriv-2",
                subject = CommunitySubjects.DERIVATIVES,
                title = "Ý nghĩa hình học của f'(x₀) = 0 là gì?",
                body = "Khi đạo hàm tại một điểm bằng 0 thì đường tiếp tuyến tại điểm đó có dạng như thế nào ạ?",
                authorId = "seed-student-b",
                authorName = "Quốc Bảo",
                createdAtMillis = baseTime + 1_200_000L,
                updatedAtMillis = baseTime + 1_200_000L,
                isResolved = false,
            )
        )
    }

    override fun observePosts(subjectFilter: String?, viewerUid: String): Flow<List<CommunityPost>> =
        combine(
            dao.observeAllPosts(),
            dao.observeAllLikes(),
            dao.observeAllComments(),
        ) { posts, likes, comments ->
            val likesByPost = likes.groupBy(CommunityLikeEntity::postId)
            val commentsByPost = comments.groupBy(CommunityCommentEntity::postId)
            posts
                .filter { subjectFilter == null || it.subject == subjectFilter }
                .map { entity ->
                    val postLikes = likesByPost[entity.id].orEmpty()
                    CommunityPost(
                        id = entity.id,
                        subject = entity.subject,
                        title = entity.title,
                        body = entity.body,
                        authorId = entity.authorId,
                        authorName = entity.authorName,
                        createdAtMillis = entity.createdAtMillis,
                        updatedAtMillis = entity.updatedAtMillis,
                        isResolved = entity.isResolved,
                        likeCount = postLikes.size,
                        isLikedByMe = postLikes.any { it.userId == viewerUid },
                        commentCount = commentsByPost[entity.id]?.size ?: 0,
                    )
                }
        }

    override fun observePost(postId: String, viewerUid: String): Flow<CommunityPost?> =
        combine(
            dao.observePost(postId),
            dao.observeAllLikes(),
            dao.observeCommentsForPost(postId),
        ) { entity, likes, comments ->
            entity?.let {
                val postLikes = likes.filter { like -> like.postId == it.id }
                CommunityPost(
                    id = it.id,
                    subject = it.subject,
                    title = it.title,
                    body = it.body,
                    authorId = it.authorId,
                    authorName = it.authorName,
                    createdAtMillis = it.createdAtMillis,
                    updatedAtMillis = it.updatedAtMillis,
                    isResolved = it.isResolved,
                    likeCount = postLikes.size,
                    isLikedByMe = postLikes.any { like -> like.userId == viewerUid },
                    commentCount = comments.size,
                )
            }
        }

    override fun observeComments(postId: String): Flow<List<CommunityComment>> =
        dao.observeCommentsForPost(postId).let { flow ->
            combine(flow) { arrays ->
                arrays.single().map {
                    CommunityComment(it.id, it.postId, it.authorId, it.authorName, it.body, it.createdAtMillis)
                }
            }
        }

    override suspend fun createPost(actor: CommunityActor, subject: String, title: String, body: String): String {
        if (!CommunityValidation.isValidPost(title, body, subject)) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        val now = clock()
        val id = UUID.randomUUID().toString()
        dao.upsertPost(
            CommunityPostEntity(
                id = id,
                subject = subject.trim(),
                title = title.trim(),
                body = body.trim(),
                authorId = actor.userId,
                authorName = actor.displayName.ifBlank { actor.userId },
                createdAtMillis = now,
                updatedAtMillis = now,
                isResolved = false,
            )
        )
        return id
    }

    override suspend fun updatePost(
        actor: CommunityActor,
        postId: String,
        subject: String,
        title: String,
        body: String,
    ) {
        if (!CommunityValidation.isValidPost(title, body, subject)) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        val existing = dao.findPost(postId) ?: throw StudyDataException(ErrorCode.NOT_FOUND)
        if (existing.authorId != actor.userId) throw StudyDataException(ErrorCode.FORBIDDEN)
        dao.upsertPost(
            existing.copy(
                subject = subject.trim(),
                title = title.trim(),
                body = body.trim(),
                updatedAtMillis = clock(),
            )
        )
    }

    override suspend fun deletePost(actor: CommunityActor, postId: String) {
        val existing = dao.findPost(postId) ?: return
        if (existing.authorId != actor.userId) throw StudyDataException(ErrorCode.FORBIDDEN)
        dao.deletePostCascade(postId)
    }

    override suspend fun setResolved(actor: CommunityActor, postId: String, resolved: Boolean) {
        val existing = dao.findPost(postId) ?: throw StudyDataException(ErrorCode.NOT_FOUND)
        if (existing.authorId != actor.userId) throw StudyDataException(ErrorCode.FORBIDDEN)
        dao.upsertPost(existing.copy(isResolved = resolved, updatedAtMillis = clock()))
    }

    override suspend fun toggleLike(actor: CommunityActor, postId: String): Boolean {
        if (dao.findPost(postId) == null) throw StudyDataException(ErrorCode.NOT_FOUND)
        return dao.toggleLike(postId, actor.userId, clock())
    }

    override suspend fun addComment(actor: CommunityActor, postId: String, body: String): String {
        if (!CommunityValidation.isValidComment(body)) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        if (dao.findPost(postId) == null) throw StudyDataException(ErrorCode.NOT_FOUND)
        val id = UUID.randomUUID().toString()
        dao.insertComment(
            CommunityCommentEntity(
                id = id,
                postId = postId,
                authorId = actor.userId,
                authorName = actor.displayName.ifBlank { actor.userId },
                body = body.trim(),
                createdAtMillis = clock(),
            )
        )
        return id
    }

    override suspend fun reportContent(
        actor: CommunityActor,
        targetType: CommunityReportTarget,
        targetId: String,
        reason: String,
    ) {
        dao.insertReport(
            CommunityReportEntity(
                targetId = targetId,
                reporterId = actor.userId,
                targetType = targetType.name,
                reason = reason.trim().ifBlank { "reported" },
                createdAtMillis = clock(),
            )
        )
    }
}
