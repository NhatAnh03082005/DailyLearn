package com.example.dailylearn

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.junit.Rule
import org.junit.Test

class KnowledgeTreeFlowTest {
    @get:Rule val app = createEmptyComposeRule()

    @Test
    fun createLearnAndReopenLinkedChildTopic() {
        val suffix = UUID.randomUUID().toString().take(8)
        val parent = "Calculus $suffix"
        val child = "Power rule $suffix"
        ActivityScenario.launch(MainActivity::class.java).use {
            openTree()
            click(R.string.tree_add_root)
            awaitText(R.string.tree_topic_name).performTextReplacement(parent)
            click(R.string.collection_save)
            awaitNode(hasText(parent)).performScrollTo().assertIsDisplayed()

            clickWithin(R.string.tree_add_child, parent)
            awaitText(R.string.tree_topic_name).performTextReplacement(child)
            awaitNode(hasText("derivatives.pdf") and hasClickAction()).performClick()
            awaitText(R.string.tree_page_number).performTextReplacement("2")
            click(R.string.collection_save)
            awaitNode(hasText(child)).performScrollTo().assertIsDisplayed()
            clickWithin(R.string.tree_mark_complete, child)
            awaitNode(hasText(label(R.string.tree_completed)) and hasAnySibling(hasText(child)))
                .performScrollTo().assertIsDisplayed()
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            openTree()
            awaitNode(hasText(parent)).performScrollTo().assertIsDisplayed()
            awaitNode(hasText(child)).performScrollTo().assertIsDisplayed()
            awaitNode(hasText(label(R.string.tree_completed)) and hasAnySibling(hasText(child)))
                .performScrollTo().assertIsDisplayed()
            clickWithin(R.string.open_source_page, child, 2)
            app.waitUntil(20_000) {
                app.onAllNodes(hasContentDescription(label(R.string.source_page, 2))).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    @Test
    fun attachBookmarkedSourceFromCollection() {
        val topic = "Linked material ${UUID.randomUUID().toString().take(8)}"
        ActivityScenario.launch(MainActivity::class.java).use {
            click(R.string.feature_account)
            clickWithin(R.string.open_pdf, "derivatives.pdf")
            click(R.string.collection_add)
            click(R.string.collection_save)
            click(R.string.back)
            click(R.string.back)

            openTree()
            click(R.string.tree_add_root)
            awaitText(R.string.tree_topic_name).performTextReplacement(topic)
            click(R.string.collection_source, "derivatives.pdf", 1, 1)
            click(R.string.collection_save)
            clickWithin(R.string.open_source_page, topic, 1)
            app.waitUntil(20_000) {
                app.onAllNodes(hasContentDescription(label(R.string.source_page, 1))).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    private fun openTree() {
        click(R.string.feature_knowledge)
        click(R.string.tree_title)
    }

    private fun click(resource: Int, vararg args: Any) {
        val node = awaitNode(hasText(label(resource, *args)) and hasClickAction())
        if (resource !in listOf(R.string.collection_save, R.string.tree_add_root, R.string.back)) node.performScrollTo()
        node.performClick()
    }

    private fun clickWithin(resource: Int, topic: String, vararg args: Any) {
        awaitNode(hasText(label(resource, *args)) and hasClickAction() and hasAnySibling(hasText(topic)))
            .performScrollTo().performClick()
    }

    private fun awaitText(resource: Int) = awaitNode(hasText(label(resource)))
    private fun awaitNode(matcher: SemanticsMatcher) = app.onNode(matcher).also {
        app.waitUntil(20_000) { app.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun label(resource: Int, vararg args: Any): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resource, *args)
}
