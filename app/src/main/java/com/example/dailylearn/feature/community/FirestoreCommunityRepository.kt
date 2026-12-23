package com.example.dailylearn.feature.community

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.account.firebase.awaitWrite
import com.example.dailylearn.feature.account.firebase.toErrorCode
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.UUID

/**
 * Cloud Firestore implementation under `/community_posts/{postId}` separated from private `/users/{uid}/` data.
 * Likes use per-UID documents (`/likes/{uid}`) inside a transaction so retries never double-count.
 */
internal class FirestoreCommunityRepository(
    private val firestore: FirebaseFirestore,
) : CommunityRepository {

    private val posts get() = firestore.collection("community_posts")

    override fun observePosts(subjectFilter: String?, viewerUid: String): Flow<List<CommunityPost>> = callbackFlow {
        val query: Query = if (subjectFilter == null) {
            posts.orderBy("createdAtMillis", Query.Direction.DESCENDING)
        } else {
            posts.whereEqualTo("subject", subjectFilter)
                .orderBy("createdAtMillis", Query.Direction.DESCENDING)
        }
        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snapshot?.documents.orEmpty().mapNotNull { doc -> doc.toCommunityPost(viewerUid) }
            trySend(list)
        }
        awaitClose { registration.remove() }
    }

    override fun observePost(postId: String, viewerUid: String): Flow<CommunityPost?> = callbackFlow {
        val registration = posts.document(postId).addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null || !snapshot.exists()) {
                trySend(null)
                return@addSnapshotListener
            }
            trySend(snapshot.toCommunityPost(viewerUid))
        }
        awaitClose { registration.remove() }
    }

    override fun observeComments(postId: String): Flow<List<CommunityComment>> = callbackFlow {
        val registration = posts.document(postId)
            .collection("comments")
            .orderBy("createdAtMillis", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    val authorId = doc.getString("authorId") ?: return@mapNotNull null
                    val body = doc.getString("body") ?: return@mapNotNull null
                    CommunityComment(
                        id = doc.id,
                        postId = postId,
                        authorId = authorId,
                        authorName = doc.getString("authorName") ?: authorId,
                        body = body,
                        createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
                    )
                }
                trySend(list)
            }
        awaitClose { registration.remove() }
    }

    override suspend fun createPost(actor: CommunityActor, subject: String, title: String, body: String): String {
        requireSignedIn(actor)
        if (!CommunityValidation.isValidPost(title, body, subject)) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        try {
            posts.document(id).set(
                mapOf(
                    "subject" to subject.trim(),
                    "title" to title.trim(),
                    "body" to body.trim(),
                    "authorId" to actor.userId,
                    "authorName" to actor.displayName.ifBlank { actor.userId },
                    "createdAtMillis" to now,
                    "updatedAtMillis" to now,
                    "isResolved" to false,
                    "likeCount" to 0L,
                    "commentCount" to 0L,
                    "likedBy" to emptyList<String>(),
                )
            ).awaitWrite()
            return id
        } catch (failure: Exception) {
            throw StudyDataException(failure.toErrorCode())
        }
    }

    override suspend fun updatePost(
        actor: CommunityActor,
        postId: String,
        subject: String,
        title: String,
        body: String,
    ) {
        requireSignedIn(actor)
        if (!CommunityValidation.isValidPost(title, body, subject)) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        try {
            posts.document(postId).update(
                mapOf(
                    "subject" to subject.trim(),
                    "title" to title.trim(),
                    "body" to body.trim(),
                    "updatedAtMillis" to System.currentTimeMillis(),
                )
            ).awaitWrite()
        } catch (failure: Exception) {
            throw StudyDataException(failure.toErrorCode())
        }
    }

    override suspend fun deletePost(actor: CommunityActor, postId: String) {
        requireSignedIn(actor)
        try {
            posts.document(postId).delete().awaitWrite()
        } catch (failure: Exception) {
            throw StudyDataException(failure.toErrorCode())
        }
    }

    override suspend fun setResolved(actor: CommunityActor, postId: String, resolved: Boolean) {
        requireSignedIn(actor)
        try {
            posts.document(postId).update(
                mapOf("isResolved" to resolved, "updatedAtMillis" to System.currentTimeMillis())
            ).awaitWrite()
        } catch (failure: Exception) {
            throw StudyDataException(failure.toErrorCode())
        }
    }

    override suspend fun toggleLike(actor: CommunityActor, postId: String): Boolean {
        requireSignedIn(actor)
        val postRef = posts.document(postId)
        val likeRef = postRef.collection("likes").document(actor.userId)
        return try {
            firestore.runTransaction { transaction ->
                val postSnap = transaction.get(postRef)
                val likeSnap = transaction.get(likeRef)
                val currentCount = (postSnap.getLong("likeCount") ?: 0L).coerceAtLeast(0L)
                @Suppress("UNCHECKED_CAST")
                val likedBy = (postSnap.get("likedBy") as? List<String>).orEmpty().toMutableSet()
                if (likeSnap.exists()) {
                    transaction.delete(likeRef)
                    likedBy.remove(actor.userId)
                    transaction.update(
                        postRef,
                        mapOf("likeCount" to (currentCount - 1L).coerceAtLeast(0L), "likedBy" to likedBy.toList()),
                    )
                    false
                } else {
                    transaction.set(likeRef, mapOf("userId" to actor.userId, "createdAtMillis" to System.currentTimeMillis()))
                    likedBy.add(actor.userId)
                    transaction.update(
                        postRef,
                        mapOf("likeCount" to (currentCount + 1L), "likedBy" to likedBy.toList()),
                    )
                    true
                }
            }.await()
        } catch (failure: Exception) {
            throw StudyDataException(failure.toErrorCode())
        }
    }

    override suspend fun addComment(actor: CommunityActor, postId: String, body: String): String {
        requireSignedIn(actor)
        if (!CommunityValidation.isValidComment(body)) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        val postRef = posts.document(postId)
        val commentId = UUID.randomUUID().toString()
        val commentRef = postRef.collection("comments").document(commentId)
        return try {
            firestore.runTransaction { transaction ->
                val postSnap = transaction.get(postRef)
                val currentCount = (postSnap.getLong("commentCount") ?: 0L).coerceAtLeast(0L)
                transaction.set(
                    commentRef,
                    mapOf(
                        "authorId" to actor.userId,
                        "authorName" to actor.displayName.ifBlank { actor.userId },
                        "body" to body.trim(),
                        "createdAtMillis" to System.currentTimeMillis(),
                    ),
                )
                transaction.update(postRef, "commentCount", currentCount + 1L)
                commentId
            }.await()
        } catch (failure: Exception) {
            throw StudyDataException(failure.toErrorCode())
        }
    }

    override suspend fun reportContent(
        actor: CommunityActor,
        targetType: CommunityReportTarget,
        targetId: String,
        reason: String,
    ) {
        requireSignedIn(actor)
        try {
            posts.document(targetId)
                .collection("reports")
                .document(actor.userId)
                .set(
                    mapOf(
                        "targetType" to targetType.name,
                        "targetId" to targetId,
                        "reporterId" to actor.userId,
                        "reason" to reason.trim().ifBlank { "reported" },
                        "createdAtMillis" to System.currentTimeMillis(),
                    )
                ).awaitWrite()
        } catch (failure: Exception) {
            throw StudyDataException(failure.toErrorCode())
        }
    }

    private fun requireSignedIn(actor: CommunityActor) {
        if (actor.isGuest || actor.userId.isBlank()) {
            throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        }
    }

    private fun DocumentSnapshot.toCommunityPost(viewerUid: String): CommunityPost? {
        val authorId = getString("authorId") ?: return null
        val title = getString("title") ?: return null
        val body = getString("body") ?: return null
        @Suppress("UNCHECKED_CAST")
        val likedBy = (get("likedBy") as? List<String>).orEmpty()
        return CommunityPost(
            id = id,
            subject = getString("subject") ?: CommunitySubjects.OTHER,
            title = title,
            body = body,
            authorId = authorId,
            authorName = getString("authorName") ?: authorId,
            createdAtMillis = getLong("createdAtMillis") ?: 0L,
            updatedAtMillis = getLong("updatedAtMillis") ?: 0L,
            isResolved = getBoolean("isResolved") ?: false,
            likeCount = (getLong("likeCount") ?: 0L).toInt(),
            isLikedByMe = viewerUid in likedBy,
            commentCount = (getLong("commentCount") ?: 0L).toInt(),
        )
    }
}
