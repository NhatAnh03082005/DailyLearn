package com.example.dailylearn

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.feature.knowledge.KnowledgeCollectionDatabase
import com.example.dailylearn.feature.knowledge.KnowledgeNote
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeCollectionDatabaseTest {
    @Test
    fun notesPreserveCitationAndRemainScopedAfterRestart() = runBlocking<Unit> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "knowledge-test-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, KnowledgeCollectionDatabase::class.java, name).build()
        val citation = Citation("doc", 3, 2, "chunk", "A passage")
        val note = KnowledgeNote("note-1", "user", "workspace", citation.documentId, citation.documentVersion,
            citation.pageNumber, citation.chunkId, citation.excerpt, "First note", 10)
        try {
            open().let { database ->
                try {
                    val dao = database.notes()
                    dao.insert(note)
                    assertEquals(0, dao.updateNote(note.id, "other", "workspace", "wrong"))
                    assertEquals(0, dao.delete(note.id, "user", "other"))
                    assertEquals(1, dao.updateNote(note.id, "user", "workspace", "Revised note"))
                } finally {
                    database.close()
                }
            }
            open().let { database ->
                try {
                    val dao = database.notes()
                    val saved = dao.observe("user", "workspace").first().single()
                    assertEquals(citation, saved.citation())
                    assertEquals("Revised note", saved.note)
                    assertTrue(dao.observe("other", "workspace").first().isEmpty())
                    assertTrue(dao.observe("user", "other").first().isEmpty())
                    assertEquals(1, dao.delete(note.id, "user", "workspace"))
                    assertTrue(dao.observe("user", "workspace").first().isEmpty())
                } finally {
                    database.close()
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
