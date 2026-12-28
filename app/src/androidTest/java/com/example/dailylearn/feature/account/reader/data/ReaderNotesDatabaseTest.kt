package com.example.dailylearn.feature.account.reader.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.feature.account.reader.domain.ReaderNotePage
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReaderNotesDatabaseTest {
    @Test
    fun notesSurviveReopenAndStayScopedToOwnerWorkspaceVersionAndPage() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databasePath = File.createTempFile("reader-notes-", ".db", context.cacheDir)
        suspend fun withNotes(action: suspend (LocalReaderNotes) -> Unit) {
            val database = Room.databaseBuilder(context, ReaderNotesDatabase::class.java, databasePath.absolutePath).build()
            try {
                action(LocalReaderNotes(database.notes()))
            } finally {
                database.close()
            }
        }
        val page = ReaderNotePage("owner", "math", "document", 2, 3)
        try {
            withNotes { it.save(page, "Review this proof") }
            withNotes { notes ->
                assertEquals("Review this proof", notes.load(page))
                assertNull(notes.load(page.copy(userId = "other")))
                assertNull(notes.load(page.copy(workspaceId = "another-workspace")))
                assertNull(notes.load(page.copy(documentId = "another-document")))
                assertNull(notes.load(page.copy(documentVersion = 1)))
                assertNull(notes.load(page.copy(pageNumber = 4)))
                notes.delete(page)
            }
            withNotes { assertNull(it.load(page)) }
        } finally {
            context.deleteDatabase(databasePath.absolutePath)
        }
    }
}
