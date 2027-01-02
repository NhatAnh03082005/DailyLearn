package com.example.dailylearn.feature.community.presentation

import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.debug.CommunityComposerRoute
import com.example.dailylearn.feature.community.data.CommunityDraftDatabase
import com.example.dailylearn.feature.community.data.CommunityPreviewDatabase
import com.example.dailylearn.feature.community.data.LocalCommunityDraftInbox
import com.example.dailylearn.feature.community.data.LocalCommunityPreviewPosts
import com.example.dailylearn.feature.community.domain.CommunityPostContent
import com.example.dailylearn.ui.theme.DailyLearnTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CommunityComposerAcceptanceTest {
    @get:Rule
    val compose = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun opensSampleByIdAndPublishesEditedBodyOnlyAfterConfirmation() {
        val fixture = JSONObject(context.assets.open("community-draft.example.json").bufferedReader().use { it.readText() })
        val sample = CommunityDraft(
            draftId = fixture.getString("draftId"),
            origin = CommunityDraft.Origin.valueOf(fixture.getString("origin")),
            postType = CommunityDraft.PostType.valueOf(fixture.getString("postType")),
            body = fixture.getString("body"),
            createdAtMillis = fixture.getLong("createdAtMillis"),
        )
        val editedBody = "Áp dụng quy tắc lũy thừa: đạo hàm của x³ là 3x²."
        val owner = StudySession("owner", "Owner", "math", "Math")
        val database = Room.inMemoryDatabaseBuilder(context, CommunityDraftDatabase::class.java).build()
        val feedDatabase = Room.inMemoryDatabaseBuilder(context, CommunityPreviewDatabase::class.java).build()
        try {
            val inbox = LocalCommunityDraftInbox(database.drafts()) { owner.userId }
            val draftId = runBlocking { inbox.submit(owner, sample) }
            val posts = LocalCommunityPreviewPosts(feedDatabase.posts(), { owner })
            val currentModel = mutableStateOf<CommunityComposerViewModel?>(null)
            fun open() = compose.runOnIdle {
                currentModel.value = CommunityComposerViewModel(owner, inbox, posts, draftId)
            }
            compose.setContent {
                DailyLearnTheme {
                    currentModel.value?.let { CommunityComposerScreen(it, onBack = { currentModel.value = null }) }
                }
            }

            open()
            edit(sample.body, "Thay đổi sẽ bỏ")
            node(R.string.back).performClick()
            node(R.string.community_discard).performClick()
            compose.runOnIdle {
                assertNull(currentModel.value)
            }
            assertTrue(runBlocking { posts.listPosts(owner) }.isEmpty())

            open()
            edit(sample.body, editedBody)
            node(R.string.community_publish).performScrollTo().performClick()
            node(R.string.community_keep_editing).performClick()
            assertTrue(runBlocking { posts.listPosts(owner) }.isEmpty())
            node(R.string.community_publish).performScrollTo().performClick()
            node(R.string.community_confirm_title).assertIsDisplayed()
            assertTrue(runBlocking { posts.listPosts(owner) }.isEmpty())
            node(R.string.community_confirm_publish).performClick()
            awaitText(context.getString(R.string.community_published))
            val post = runBlocking { posts.listPosts(owner) }.single()
            assertEquals(draftId, post.requestId)
            assertEquals(CommunityPostContent(sample.postType, editedBody), post.content)
        } finally {
            feedDatabase.close()
            database.close()
        }
    }

    @Test
    fun secondProfileReadsBothPostTypesAndCanFilterBySubject() {
        val author = StudySession("author", "A", "math", "Math")
        val reader = StudySession("reader", "B", "physics", "Physics")
        var active = author
        val drafts = Room.inMemoryDatabaseBuilder(context, CommunityDraftDatabase::class.java).build()
        val database = Room.inMemoryDatabaseBuilder(context, CommunityPreviewDatabase::class.java).build()
        try {
            val posts = LocalCommunityPreviewPosts(database.posts(), { active })
            val inbox = LocalCommunityDraftInbox(drafts.drafts()) { active.userId }
            val currentModel = mutableStateOf<CommunityComposerViewModel?>(null)
            val feed = CommunityFeedViewModel(reader, posts)
            compose.setContent {
                DailyLearnTheme {
                    val model = currentModel.value
                    if (model != null) {
                        CommunityComposerScreen(model, onBack = { currentModel.value = null })
                    } else {
                        CommunityFeedScreen(feed, onNewPost = {}, onBack = {})
                    }
                }
            }
            compose.runOnIdle { currentModel.value = CommunityComposerViewModel(author, inbox, posts) }
            editNewPost("Toán", "Vì sao cần lấy đạo hàm?")
            node(R.string.community_publish).performScrollTo().performClick()
            node(R.string.community_keep_editing).performClick()
            assertTrue(runBlocking { posts.listPosts(author) }.isEmpty())
            confirmPublish()

            compose.runOnIdle { currentModel.value = CommunityComposerViewModel(author, inbox, posts) }
            node(R.string.community_type_solution).performClick()
            editNewPost("Vật lý", "Gia tốc là đạo hàm của vận tốc.")
            confirmPublish()

            compose.runOnIdle {
                active = reader
                currentModel.value = null
            }
            awaitText("Vì sao cần lấy đạo hàm?")
            awaitText("Gia tốc là đạo hàm của vận tốc.")
            val readPosts = runBlocking { posts.listPosts(reader) }
            assertEquals(
                setOf(CommunityDraft.PostType.QUESTION, CommunityDraft.PostType.SOLUTION),
                readPosts.map { it.content.type }.toSet(),
            )
            assertTrue(readPosts.all { it.authorId == author.userId })

            val filter = hasSetTextAction() and hasText(context.getString(R.string.community_filter_subject))
            compose.onNode(filter).performTextReplacement("vật lý")
            awaitText("Gia tốc là đạo hàm của vận tốc.")
            compose.onNodeWithText("Vì sao cần lấy đạo hàm?").assertDoesNotExist()

            compose.onNode(filter).performTextReplacement("Hóa học")
            node(R.string.community_no_matches).assertIsDisplayed()
        } finally {
            database.close()
            drafts.close()
        }
    }

    @Test
    fun draftRouteEncodesIdAndMissingDraftOffersBack() {
        val id = "missing #?%"
        val uri = Uri.parse(CommunityComposerRoute.forDraft(id))
        assertEquals(listOf("community", "compose", id), uri.pathSegments)
        assertNull(uri.query)
        assertNull(uri.fragment)

        val session = StudySession("owner", "Owner", "math", "Math")
        val drafts = Room.inMemoryDatabaseBuilder(context, CommunityDraftDatabase::class.java).build()
        val database = Room.inMemoryDatabaseBuilder(context, CommunityPreviewDatabase::class.java).build()
        try {
            val inbox = LocalCommunityDraftInbox(drafts.drafts()) { session.userId }
            val posts = LocalCommunityPreviewPosts(database.posts(), { session })
            val model = CommunityComposerViewModel(session, inbox, posts, uri.lastPathSegment)
            compose.setContent { DailyLearnTheme { CommunityComposerScreen(model, onBack = {}) } }
            awaitText(context.getString(R.string.community_missing_draft))
            node(R.string.community_publish).assertDoesNotExist()
            assertTrue(runBlocking { posts.listPosts(session) }.isEmpty())
        } finally {
            database.close()
            drafts.close()
        }
    }

    private fun confirmPublish() {
        node(R.string.community_publish).performScrollTo().performClick()
        node(R.string.community_confirm_publish).performClick()
        awaitText(context.getString(R.string.community_published))
    }

    private fun editNewPost(subject: String, text: String) {
        val subjectField = hasSetTextAction() and hasText(context.getString(R.string.community_subject_optional))
        compose.onNode(subjectField).performScrollTo().performTextReplacement(subject)
        compose.onNode(hasTestTag(COMMUNITY_BODY_FIELD)).performScrollTo().performTextReplacement(text)
    }

    private fun edit(original: String, edited: String) {
        val field = hasTestTag(COMMUNITY_BODY_FIELD)
        compose.waitUntil(30_000) { compose.onAllNodes(field).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(field).assertTextContains(original).performScrollTo().performTextReplacement(edited)
    }

    private fun node(id: Int) = compose.onNodeWithText(context.getString(id))

    private fun awaitText(text: String) {
        compose.waitUntil(30_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).assertIsDisplayed()
    }
}
