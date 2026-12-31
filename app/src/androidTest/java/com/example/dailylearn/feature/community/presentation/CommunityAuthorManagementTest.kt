package com.example.dailylearn.feature.community.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.example.dailylearn.R
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.domain.CommunityBoard
import com.example.dailylearn.feature.community.domain.CommunityComment
import com.example.dailylearn.feature.community.domain.CommunityDeck
import com.example.dailylearn.feature.community.domain.CommunityDeckContent
import com.example.dailylearn.feature.community.domain.CommunityDeckImport
import com.example.dailylearn.feature.community.domain.CommunityDeckSummary
import com.example.dailylearn.feature.community.domain.CommunityPage
import com.example.dailylearn.feature.community.domain.CommunityPost
import com.example.dailylearn.feature.community.domain.CommunityPostContent
import com.example.dailylearn.feature.community.domain.CommunityTerms
import com.example.dailylearn.feature.community.domain.ContentType
import com.example.dailylearn.feature.community.domain.ModerationItem
import com.example.dailylearn.feature.community.domain.ModerationStatus
import com.example.dailylearn.feature.community.domain.ReportResult
import com.example.dailylearn.feature.community.domain.ReportTarget
import com.example.dailylearn.ui.theme.DailyLearnTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CommunityAuthorManagementTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun editDeleteAndResolveRequireAuthorActions() {
        val post = CommunityPost(
            authorId = "owner",
            requestId = "request",
            id = "post",
            content = CommunityPostContent(
                CommunityDraft.PostType.QUESTION,
                "Nội dung cũ",
                "Tiêu đề",
                "Toán",
            ),
            publishedAtMillis = 1L,
        )
        val board = FakeCommunityBoard(post)
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        var showAuthorActions by mutableStateOf(false)
        compose.setContent {
            DailyLearnTheme {
                if (showAuthorActions) {
                    CommunityAuthorActions(board, post.copy(content = board.edited?.content ?: post.content), {}, {})
                } else {
                    CommunityEditPostScreen(board, post.id, {})
                }
            }
        }
        compose.waitUntil(5_000) {
            compose.onAllNodes(
                androidx.compose.ui.test.hasText(context.getString(R.string.community_body)),
            ).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Nội dung cũ").performTextReplacement("Nội dung mới")
        compose.onNodeWithText(context.getString(R.string.community_save_changes)).performClick()
        compose.waitUntil(5_000) { board.edited != null }
        assertEquals("Nội dung mới", board.edited?.content?.body)

        compose.runOnIdle { showAuthorActions = true }
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.community_mark_resolved)).performClick()
        compose.waitUntil(5_000) { board.resolved == true }
        assertTrue(board.resolved == true)

        compose.onNodeWithText(context.getString(R.string.community_delete)).performClick()
        compose.onNodeWithText(context.getString(R.string.community_delete_confirm)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.community_confirm)).performClick()
        compose.waitUntil(5_000) { board.deleted }
        assertTrue(board.deleted)
    }
}

private class FakeCommunityBoard(private var current: CommunityPost) : CommunityBoard {
    var edited: CommunityPost? = null
    var deleted = false
    var resolved = false

    override suspend fun listPosts(session: StudySession) = listOf(current)
    override suspend fun publish(session: StudySession, requestId: String, content: CommunityPostContent) = current
    override suspend fun posts(session: StudySession, before: String?) = CommunityPage(listOf(current), null)
    override suspend fun post(id: String) = edited ?: current
    override suspend fun toggleLike(postId: String, enabled: Boolean) = enabled to 0
    override suspend fun toggleSave(postId: String, enabled: Boolean) = enabled
    override suspend fun editPost(postId: String, content: CommunityPostContent): CommunityPost {
        edited = current.copy(content = content)
        current = edited!!
        return current
    }
    override suspend fun deletePost(postId: String) {
        deleted = true
    }
    override suspend fun setResolved(postId: String, resolved: Boolean): Boolean {
        this.resolved = resolved
        return resolved
    }
    override suspend fun ownedPosts(before: String?) = CommunityPage(listOf(current), null)
    override suspend fun savedPosts(before: String?) = CommunityPage<CommunityPost>(emptyList(), null)
    override suspend fun comments(postId: String, before: String?) = CommunityPage<CommunityComment>(emptyList(), null)
    override suspend fun comment(postId: String, requestId: String, body: String) = Unit
    override suspend fun decks(before: String?) = CommunityPage<CommunityDeckSummary>(emptyList(), null)
    override suspend fun deck(id: String): CommunityDeck = error("unused")
    override suspend fun publishDeck(requestId: String, content: CommunityDeckContent) = Unit
    override suspend fun terms() = CommunityTerms(1, true)
    override suspend fun acceptTerms(version: Int) = Unit
    override suspend fun report(target: ReportTarget) = ReportResult("report", false, ModerationStatus.VISIBLE)
    override suspend fun status(target: ReportTarget) = ModerationStatus.VISIBLE
    override suspend fun blockedUsers() = emptyList<String>()
    override suspend fun setBlocked(userId: String, blocked: Boolean) = Unit
    override suspend fun canModerate() = false
    override suspend fun reviewQueue() = emptyList<ModerationItem>()
    override suspend fun resolve(target: ReportTarget, status: ModerationStatus) = Unit
}

