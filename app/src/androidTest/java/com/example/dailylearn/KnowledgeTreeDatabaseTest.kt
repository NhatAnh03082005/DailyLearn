package com.example.dailylearn

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.feature.knowledge.KnowledgeTreeDatabase
import com.example.dailylearn.feature.knowledge.KnowledgeTopic
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeTreeDatabaseTest {
    @Test
    fun hierarchyAndSourceSurviveReopenAndRejectInvalidRelations() = runBlocking<Unit> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "tree-test-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, KnowledgeTreeDatabase::class.java, name).build()
        val root = KnowledgeTopic("root", "user", "space", "Calculus", null, 0)
        val child = KnowledgeTopic("child", "user", "space", "Power rule", "root", 0,
            documentId = "doc", documentVersion = 2, pageNumber = 3)
        val sibling = KnowledgeTopic("sibling", "user", "space", "Limits", "root", 0)
        try {
            val first = open()
            try {
                val dao = first.topics()
                dao.save(root, true)
                dao.save(child, true)
                dao.save(sibling, true)
                dao.move(sibling.id, "user", "space", -1)
                assertFalse(dao.deleteLeaf(root.id, "user", "space"))
                try {
                    dao.save(root.copy(parentId = child.id), false)
                    error("Cycle was accepted")
                } catch (_: IllegalArgumentException) { }
                try {
                    dao.save(child.copy(id = "wrong", workspaceId = "other"), true)
                    error("Cross-workspace parent was accepted")
                } catch (_: IllegalArgumentException) { }
                assertEquals(1, dao.setCompleted(child.id, "user", "space", true))
                assertEquals(0, dao.setCompleted(child.id, "other", "space", true))
            } finally { first.close() }
            val second = open()
            try {
                val dao = second.topics()
                val topics = dao.observe("user", "space").first()
                assertEquals(listOf("sibling", "child"), topics.filter { it.parentId == "root" }.map { it.id })
                val saved = topics.single { it.id == "child" }
                assertEquals(child.citation(), saved.citation())
                assertTrue(saved.completed)
                assertTrue(dao.observe("other", "space").first().isEmpty())
                assertTrue(dao.deleteLeaf(child.id, "user", "space"))
                assertTrue(dao.deleteLeaf(sibling.id, "user", "space"))
                assertTrue(dao.deleteLeaf(root.id, "user", "space"))
            } finally { second.close() }
        } finally { context.deleteDatabase(name) }
    }
}
