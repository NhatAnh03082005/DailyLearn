package com.example.dailylearn.feature.community.domain

import com.example.dailylearn.core.model.StudySession

internal data class CommunityPage<out T>(val items: List<T>, val next: String?)
internal data class PublicCard(val question: String, val answer: String)
internal data class CommunityDeckContent(val title: String, val topic: String, val cards: List<PublicCard>)
internal data class CommunityDeck(val id: String, val version: Int, val content: CommunityDeckContent)
internal data class CommunityDeckSummary(val id: String, val title: String, val topic: String, val count: Int)
internal data class CommunityComment(val id: String, val authorId: String, val body: String)
internal data class CommunityTerms(val version: Int, val accepted: Boolean)
internal data class CommunityDeckImport(val deckId: String, val alreadyImported: Boolean)

internal enum class ContentType { POST, COMMENT, CHAT_MESSAGE, CHAT_ATTACHMENT }
internal enum class ModerationStatus { VISIBLE, PENDING_REVIEW, REMOVED }
internal data class ReportTarget(val type: ContentType, val id: String, val conversationId: String? = null)
internal data class ReportResult(val id: String, val alreadyReported: Boolean, val status: ModerationStatus)
internal data class ModerationItem(val target: ReportTarget, val body: String?)

internal interface CommunitySafety {
    suspend fun terms(): CommunityTerms
    suspend fun acceptTerms(version: Int)
    suspend fun report(target: ReportTarget): ReportResult
    suspend fun status(target: ReportTarget): ModerationStatus
    suspend fun blockedUsers(): List<String>
    suspend fun setBlocked(userId: String, blocked: Boolean)
}

internal interface CommunityBoard : CommunityPostRepository, CommunitySafety {
    suspend fun posts(session: StudySession, before: String? = null): CommunityPage<CommunityPost>
    suspend fun post(id: String): CommunityPost
    suspend fun toggleLike(postId: String, enabled: Boolean): Pair<Boolean, Int>
    suspend fun toggleSave(postId: String, enabled: Boolean): Boolean
    suspend fun editPost(postId: String, content: CommunityPostContent): CommunityPost
    suspend fun deletePost(postId: String)
    suspend fun setResolved(postId: String, resolved: Boolean): Boolean
    suspend fun ownedPosts(before: String? = null): CommunityPage<CommunityPost>
    suspend fun savedPosts(before: String? = null): CommunityPage<CommunityFeedItem>
    suspend fun comments(postId: String, before: String? = null): CommunityPage<CommunityComment>
    suspend fun comment(postId: String, requestId: String, body: String)
    suspend fun decks(before: String? = null): CommunityPage<CommunityDeckSummary>
    suspend fun deck(id: String): CommunityDeck
    suspend fun publishDeck(requestId: String, content: CommunityDeckContent)
    suspend fun canModerate(): Boolean
    suspend fun reviewQueue(): List<ModerationItem>
    suspend fun resolve(target: ReportTarget, status: ModerationStatus)
}
