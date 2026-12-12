package com.example.dailylearn

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.feature.knowledge.SearchHistoryDatabase
import com.example.dailylearn.feature.knowledge.SearchHistoryEntry
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHistoryDatabaseTest {
    @Test
    fun historySurvivesRestartAndIsScopedAndBounded() = runBlocking<Unit> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "history-test-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, SearchHistoryDatabase::class.java, name).build()
        try {
            val first = open()
            try {
                for (number in 1..12) {
                    first.history().save(SearchHistoryEntry("student", "math", "query $number", number.toLong()))
                }
                first.history().save(SearchHistoryEntry("other", "math", "private", 100))
                first.history().save(SearchHistoryEntry("student", "physics", "private", 100))
            } finally {
                first.close()
            }
            val reopened = open()
            try {
                val entries = reopened.history().observe("student", "math").first()
                assertEquals(10, entries.size)
                assertEquals("query 12", entries.first().query)
                assertTrue(entries.none { it.query == "query 1" || it.query == "private" })
                assertEquals("private", reopened.history().observe("other", "math").first().single().query)
            } finally {
                reopened.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
