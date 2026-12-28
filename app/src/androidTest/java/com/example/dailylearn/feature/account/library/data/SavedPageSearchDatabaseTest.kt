package com.example.dailylearn.feature.account.library.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SavedPageSearchDatabaseTest {
    @Test
    fun bindsUnicodeKeywordsAndIsolatesWorkspaceAndVersions() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, SavedPageSearchDatabase::class.java).build()
        try {
            val dao = database.pages()
            val current = SavedPage(owner = "a", workspace = "math", documentId = "notes", version = 1,
                page = 2, title = "Calculus", text = "Quy tắc đạo hàm lũy thừa")
            dao.insert(listOf(current, current.copy(owner = "b"), current.copy(workspace = "private"),
                current.copy(page = 3, text = "Hình học")))
            val hits = dao.search("a", "math", "\"đạo\" \"hàm\"")
            assertEquals(1, hits.size)
            assertEquals(2, hits.single().page)
            dao.remove("a", "math", "notes")
            dao.insert(listOf(current.copy(version = 2, page = 4)))
            val updated = dao.search("a", "math", "\"đạo\"")
            assertEquals(1, updated.size)
            assertEquals(2, updated.single().version)
            assertEquals(4, updated.single().page)
            assertEquals(1, dao.search("b", "math", "\"đạo\"").size)
        } finally {
            database.close()
        }
    }
}
