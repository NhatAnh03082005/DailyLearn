package com.example.dailylearn.feature.community

import kotlinx.coroutines.flow.Flow

internal interface CommunityRepository {
    fun observePosts(subjectFilter: String?, viewerUid: String): Flow<List<CommunityPost>>
    fun observePost(postId: String, viewerUid: String): Flow<CommunityPost?>
    fun observeComments(postId: String): Flow<List<CommunityComment>>

    suspend fun createPost(actor: CommunityActor, subject: String, title: String, body: String): String
    suspend fun updatePost(actor: CommunityActor, postId: String, subject: String, title: String, body: String)
    suspend fun deletePost(actor: CommunityActor, postId: String)
    suspend fun setResolved(actor: CommunityActor, postId: String, resolved: Boolean)
    suspend fun toggleLike(actor: CommunityActor, postId: String): Boolean
    suspend fun addComment(actor: CommunityActor, postId: String, body: String): String
    suspend fun reportContent(
        actor: CommunityActor,
        targetType: CommunityReportTarget,
        targetId: String,
        reason: String,
    )
}
