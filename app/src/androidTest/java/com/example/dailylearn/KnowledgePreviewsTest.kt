package com.example.dailylearn

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test

class KnowledgePreviewsTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun opensAiSummaryPreviewFromKnowledgeSearch() {
        click(R.string.feature_knowledge)
        click(R.string.summary_preview_title)

        awaitNode(hasText("Xem trước · Đang phát triển")).assertIsDisplayed()
        awaitText(R.string.summary_preview_settings).assertIsDisplayed()
        awaitNode(hasText("derivatives.pdf")).assertIsDisplayed()
        awaitText(R.string.summary_preview_generate).assertIsNotEnabled()
        awaitText(R.string.summary_preview_example).performScrollTo().assertIsDisplayed()

        click(R.string.back)
        awaitText(R.string.feature_knowledge).assertIsDisplayed()
    }

    @Test
    fun opensKnowledgeTreePreviewFromKnowledgeSearch() {
        click(R.string.feature_knowledge)
        click(R.string.tree_preview_title)

        awaitNode(hasText("Xem trước · Đang phát triển")).assertIsDisplayed()
        awaitText(R.string.tree_preview_root).assertIsDisplayed()
        awaitNode(hasText("derivatives.pdf")).assertIsDisplayed()
        awaitText(R.string.tree_preview_definition).assertIsDisplayed()
        awaitText(R.string.tree_preview_power_rule).performScrollTo().assertIsDisplayed()
        awaitText(R.string.tree_preview_example).performScrollTo().assertIsDisplayed()

        click(R.string.back)
        awaitText(R.string.feature_knowledge).assertIsDisplayed()
    }

    private fun click(resource: Int) {
        awaitNode(hasText(app.activity.getString(resource)) and hasClickAction()).performClick()
    }

    private fun awaitText(resource: Int) = awaitNode(hasText(app.activity.getString(resource)))

    private fun awaitNode(matcher: SemanticsMatcher) = app.onNode(matcher).also {
        app.waitUntil(timeoutMillis = 15_000) {
            app.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
