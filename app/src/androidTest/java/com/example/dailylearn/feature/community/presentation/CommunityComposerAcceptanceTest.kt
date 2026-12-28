package com.example.dailylearn.feature.community.presentation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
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
import com.example.dailylearn.feature.community.data.CommunityDraftDatabase
import com.example.dailylearn.feature.community.data.LocalCommunityDraftInbox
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
        try {
            val inbox = LocalCommunityDraftInbox(database.drafts()) { owner.userId }
            val draftId = runBlocking { inbox.submit(owner, sample) }
            val posts = mutableListOf<CommunityDraft>()
            val currentModel = mutableStateOf<CommunityComposerViewModel?>(null)
            fun open() = compose.runOnIdle {
                currentModel.value = CommunityComposerViewModel(owner, draftId, inbox) { _, draft -> posts.add(draft) }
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
                assertTrue(posts.isEmpty())
            }

            open()
            edit(sample.body, editedBody)
            node(R.string.community_publish).performScrollTo().performClick()
            node(R.string.community_keep_editing).performClick()
            compose.runOnIdle { assertTrue(posts.isEmpty()) }
            node(R.string.community_publish).performScrollTo().performClick()
            node(R.string.community_confirm_title).assertIsDisplayed()
            compose.runOnIdle { assertTrue(posts.isEmpty()) }
            node(R.string.community_confirm_publish).performClick()
            node(R.string.community_published).assertIsDisplayed()
            compose.runOnIdle { assertEquals(listOf(sample.copy(body = editedBody)), posts) }
        } finally {
            database.close()
        }
    }

    private fun edit(original: String, edited: String) {
        val field = hasTestTag(COMMUNITY_BODY_FIELD)
        compose.waitUntil(30_000) { compose.onAllNodes(field).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(field).assertTextContains(original).performScrollTo().performTextReplacement(edited)
    }

    private fun node(id: Int) = compose.onNodeWithText(context.getString(id))
}
