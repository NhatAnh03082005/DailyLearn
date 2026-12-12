package com.example.dailylearn

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.feature.knowledge.SummaryDatabase
import com.example.dailylearn.feature.knowledge.SummarySegment
import com.example.dailylearn.feature.knowledge.SummaryVersion
import com.example.dailylearn.feature.knowledge.encodeSummarySegments
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryDatabaseTest {
    @Test
    fun revisionsPreserveSourceAndRejectStaleWrites() = runBlocking<Unit> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "summary-test-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, SummaryDatabase::class.java, name).build()
        val citation = Citation("doc", 2, 3, "chunk", "Source text")
        val original = SummaryVersion("id-1", "group", 1, "user", "space", "doc", 2,
            encodeSummarySegments(listOf(SummarySegment("First summary", listOf(citation)))), 10)
        val edited = original.copy(id = "id-2", revision = 2, createdAtMillis = 20,
            segmentsJson = encodeSummarySegments(listOf(SummarySegment("Edited summary", listOf(citation)))))
        try {
            val first = open()
            try {
                first.summaries().save(original, 0)
                first.summaries().save(edited, 1)
                try {
                    first.summaries().save(edited.copy(id = "stale"), 1)
                    error("Stale write was accepted")
                } catch (_: IllegalStateException) { }
            } finally { first.close() }
            val second = open()
            try {
                val dao = second.summaries()
                val versions = dao.observe("user", "space").first()
                assertEquals(listOf(2, 1), versions.map { it.revision })
                assertEquals(citation, versions.first().segments().single().citations.single())
                assertEquals("First summary", versions.last().segments().single().text)
                assertTrue(dao.observe("other", "space").first().isEmpty())
                assertTrue(dao.observe("user", "other").first().isEmpty())
            } finally { second.close() }
        } finally { context.deleteDatabase(name) }
    }
}
