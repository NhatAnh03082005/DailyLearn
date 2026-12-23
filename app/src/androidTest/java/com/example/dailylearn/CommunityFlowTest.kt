package com.example.dailylearn

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test

class CommunityFlowTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun postsQuestionTogglesLikeCommentsAndMarksResolved() {
        awaitText(label(R.string.nav_community)).performClick()
        click(R.string.viet_community_ask_btn)

        val title = "Hỏi về quy tắc lũy thừa"
        val body = "Làm sao tính đạo hàm của x^5 nhanh nhất?"
        awaitText(label(R.string.viet_community_post_title)).scrollIfNeeded().performTextReplacement(title)
        awaitText(label(R.string.viet_community_post_body)).scrollIfNeeded().performTextReplacement(body)
        click(R.string.viet_community_publish)

        // Post detail opens automatically.
        awaitText(title).scrollIfNeeded().assertIsDisplayed()
        awaitText("${label(R.string.viet_community_like)} (0)").scrollIfNeeded().performClick()
        awaitText("${label(R.string.viet_community_unlike)} (1)").scrollIfNeeded().assertIsDisplayed()
        awaitText("${label(R.string.viet_community_unlike)} (1)").scrollIfNeeded().performClick()
        awaitText("${label(R.string.viet_community_like)} (0)").scrollIfNeeded().assertIsDisplayed()

        // Add comment and mark resolved.
        awaitText(label(R.string.viet_community_comment_hint)).scrollIfNeeded()
            .performTextReplacement("Đưa số mũ 5 xuống: 5x^4.")
        click(R.string.viet_community_comment_send)
        awaitText("Đưa số mũ 5 xuống: 5x^4.").scrollIfNeeded().assertIsDisplayed()

        click(R.string.viet_community_mark_resolved)
        awaitText(label(R.string.viet_community_resolved)).scrollIfNeeded().assertIsDisplayed()
        awaitText(label(R.string.viet_community_share)).scrollIfNeeded().assertIsDisplayed()

        // Edit post and confirm saving returns to the existing detail screen without stacking a duplicate.
        click(R.string.viet_community_edit)
        val editedTitle = "Hỏi về quy tắc lũy thừa (đã cập nhật)"
        awaitText(label(R.string.viet_community_post_title)).scrollIfNeeded().performTextReplacement(editedTitle)
        click(R.string.viet_save)
        awaitText(editedTitle).scrollIfNeeded().assertIsDisplayed()
        click(R.string.back)
        awaitText(label(R.string.viet_community_ask_btn)).scrollIfNeeded().assertIsDisplayed()
    }

    private fun label(res: Int, vararg args: Any) = app.activity.getString(res, *args)
    private fun click(res: Int, vararg args: Any) = awaitText(label(res, *args)).scrollIfNeeded().performClick()
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.scrollIfNeeded() = apply {
        runCatching { performScrollTo() }
    }
    private fun awaitText(text: String) = app.onNodeWithText(text).also {
        app.waitUntil(15_000) { app.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
}
