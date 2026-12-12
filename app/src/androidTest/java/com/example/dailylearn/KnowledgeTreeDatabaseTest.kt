package com.example.dailylearn

import androidx.room.Room
import android.database.sqlite.SQLiteDatabase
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
        fun open() = Room.databaseBuilder(context, KnowledgeTreeDatabase::class.java, name)
            .addMigrations(KnowledgeTreeDatabase.MIGRATION_1_2).build()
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
                dao.moveOnMap(child.id, "user", "space", 213.5f, 410f)
                try {
                    dao.moveOnMap(child.id, "other", "space", 1f, 1f)
                    error("Cross-user position update was accepted")
                } catch (_: IllegalStateException) { }
            } finally { first.close() }
            val second = open()
            try {
                val dao = second.topics()
                val topics = dao.observe("user", "space").first()
                assertEquals(listOf("sibling", "child"), topics.filter { it.parentId == "root" }.map { it.id })
                val saved = topics.single { it.id == "child" }
                assertEquals(child.citation(), saved.citation())
                assertTrue(saved.completed)
                assertEquals(213.5f, saved.mapX!!, 0.001f)
                assertEquals(410f, saved.mapY!!, 0.001f)
                assertTrue(dao.observe("other", "space").first().isEmpty())
                assertTrue(dao.deleteLeaf(child.id, "user", "space"))
                assertTrue(dao.deleteLeaf(sibling.id, "user", "space"))
                assertTrue(dao.deleteLeaf(root.id, "user", "space"))
            } finally { second.close() }
        } finally { context.deleteDatabase(name) }
    }

    @Test
    fun migrationKeepsExistingTree() = runBlocking<Unit> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "tree-migration-${UUID.randomUUID()}.db"
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        try {
            SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS knowledge_topics (
                        id TEXT NOT NULL, userId TEXT NOT NULL, workspaceId TEXT NOT NULL,
                        title TEXT NOT NULL, parentId TEXT, position INTEGER NOT NULL,
                        completed INTEGER NOT NULL, documentId TEXT, documentVersion INTEGER,
                        pageNumber INTEGER, PRIMARY KEY(id)
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_knowledge_topics_userId_workspaceId ON knowledge_topics (userId, workspaceId)")
                db.execSQL("INSERT INTO knowledge_topics (id, userId, workspaceId, title, position, completed) VALUES ('old', 'user', 'space', 'Existing', 0, 0)")
                db.version = 1
            }
            val database = Room.databaseBuilder(context, KnowledgeTreeDatabase::class.java, name)
                .addMigrations(KnowledgeTreeDatabase.MIGRATION_1_2).build()
            try {
                val topic = database.topics().observe("user", "space").first().single()
                assertEquals("Existing", topic.title)
                assertEquals(null, topic.mapX)
                database.topics().moveOnMap(topic.id, "user", "space", 50f, 60f)
                assertEquals(50f, database.topics().observe("user", "space").first().single().mapX!!, 0.001f)
            } finally { database.close() }
        } finally { context.deleteDatabase(name) }
    }
}
