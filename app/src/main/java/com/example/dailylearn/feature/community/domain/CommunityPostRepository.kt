package com.example.dailylearn.feature.community.domain

import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.model.StudySession

internal data class CommunityPostContent(
    val type: CommunityDraft.PostType,
    val body: String,
    val title: String? = null,
    val subject: String? = null,
) {
    fun normalized() = copy(
        body = body.trim(),
        title = title?.trim()?.ifEmpty { null },
        subject = subject?.trim()?.ifEmpty { null },
    )
}

internal sealed interface CommunityFeedItem {
    val id: String
}

internal data class UnavailableSavedPost(override val id: String) : CommunityFeedItem

internal data class CommunityPost(
    val authorId: String,
    val requestId: String,
    val content: CommunityPostContent,
    val publishedAtMillis: Long,
    override val id: String = requestId,
    val likeCount: Int = 0,
    val likedByViewer: Boolean = false,
    val savedByViewer: Boolean = false,
    val resolved: Boolean = false,
) : CommunityFeedItem

internal interface CommunityPostRepository {
    suspend fun listPosts(session: StudySession): List<CommunityPost>

    /** Repeating the same request for the same author and content returns the existing post. */
    suspend fun publish(session: StudySession, requestId: String, content: CommunityPostContent): CommunityPost
}
