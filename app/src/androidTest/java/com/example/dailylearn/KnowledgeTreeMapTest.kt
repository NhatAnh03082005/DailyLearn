package com.example.dailylearn

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.feature.knowledge.KnowledgeTreeDatabase
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class KnowledgeTreeMapTest {
    @get:Rule val app = createEmptyComposeRule()

    @Test
    fun movingATopicPersistsItsMapPosition() {
        val title = "Map topic ${UUID.randomUUID().toString().take(8)}"
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dao = KnowledgeTreeDatabase.get(context).topics()
        fun topic() = runBlocking {
            dao.observe("demo-student", "demo-math").first().first { it.title == title }
        }
        var movedX = 0f
        var movedY = 0f
        ActivityScenario.launch(MainActivity::class.java).use {
            click(R.string.feature_knowledge)
            click(R.string.tree_title)
            click(R.string.tree_add_root)
            awaitNode(hasText(label(R.string.tree_topic_name))).performTextReplacement(title)
            click(R.string.collection_save)
            awaitNode(hasText(title)).performScrollTo().assertIsDisplayed()
            click(R.string.tree_open_map)
            val id = topic().id
            val node = app.onNodeWithTag("tree-map-node-$id")
            node.performScrollTo().performClick()
            click(R.string.tree_map_right)
            app.waitUntil(20_000) { topic().mapX != null }
            val afterButton = topic()
            assertNotNull(afterButton.mapY)
            node.performScrollTo().performTouchInput {
                swipe(start = center, end = center + Offset(90f, 90f), durationMillis = 500)
            }
            app.waitUntil(20_000) {
                val updated = topic()
                updated.mapX != afterButton.mapX || updated.mapY != afterButton.mapY
            }
            val updated = topic()
            movedX = updated.mapX!!
            movedY = updated.mapY!!
            assertTrue(movedX > afterButton.mapX!!)
            assertTrue(movedY > afterButton.mapY!!)
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            click(R.string.feature_knowledge)
            click(R.string.tree_title)
            click(R.string.tree_open_map)
            app.onNodeWithTag("tree-map-node-${topic().id}").performScrollTo().assertIsDisplayed()
            assertEquals(movedX, topic().mapX!!, 0.001f)
            assertEquals(movedY, topic().mapY!!, 0.001f)
        }
    }

    private fun click(resource: Int) {
        val node = awaitNode(hasText(label(resource)) and hasClickAction())
        if (resource != R.string.collection_save && resource != R.string.tree_add_root &&
            resource != R.string.tree_map_right
        ) node.performScrollTo()
        node.performClick()
    }

    private fun awaitNode(matcher: SemanticsMatcher) = app.onNode(matcher).also {
        app.waitUntil(20_000) { app.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun label(resource: Int) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resource)
}
