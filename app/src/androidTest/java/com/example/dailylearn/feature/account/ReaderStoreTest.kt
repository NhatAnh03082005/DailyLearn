package com.example.dailylearn.feature.account

import com.example.dailylearn.feature.account.data.OfflineDocumentEntity
import com.example.dailylearn.feature.account.data.OfflineStatus
import com.example.dailylearn.feature.account.reader.ReaderStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderStoreTest {
    private val database = inMemoryAccountDatabase()
    private val store = ReaderStore(testContext, database.reader(), paths = null)

    @After
    fun close() = database.close()

    @Test
    fun savesPositionAndBookmarksPerAccountAndMarksThemForSync() = runBlocking {
        store.savePosition(sessionA, "doc", 1, 2)
        store.setBookmarked(sessionA, "doc", 1, 2, bookmarked = true)
        store.setBookmarked(sessionA, "doc", 1, 1, bookmarked = true)
        store.setBookmarked(sessionA, "doc", 1, 1, bookmarked = false)

        val state = requireNotNull(store.load(sessionA, "doc"))
        assertEquals(2, state.pageNumber)
        assertEquals(listOf(2), state.bookmarks)
        assertEquals(listOf(2), store.observeBookmarks(sessionA, "doc").first())
        assertTrue(database.reader().pendingSync(sessionA.userId).single().pendingSync)
        // Another account on the same device and workspace sees nothing.
        assertNull(store.load(sessionB, "doc"))
        assertTrue(database.reader().pendingSync(sessionB.userId).isEmpty())
    }

    @Test
    fun keepsSyncFlagWhenChangedAfterAPush() = runBlocking {
        store.savePosition(sessionA, "doc", 1, 1)
        val sent = database.reader().pendingSync(sessionA.userId).single()
        Thread.sleep(5)
        store.savePosition(sessionA, "doc", 1, 2)
        database.reader().markSynced(
            sent.userId, sent.workspaceId, sent.documentId, sent.positionUpdatedAtMillis, sent.bookmarksUpdatedAtMillis,
        )
        assertEquals(2, database.reader().pendingSync(sessionA.userId).single().pageNumber)
    }

    @Test
    fun offlineStatusUpdatesOnlyTheRecordedVersion() = runBlocking {
        val dao = database.offline()
        val entry = OfflineDocumentEntity(
            sessionA.userId, sessionA.workspaceId, sessionA.workspaceName, "doc", 2, "a.pdf", "application/pdf",
            "path", 2, "/tmp/a.pdf", 0, OfflineStatus.DOWNLOADING, null, 1,
        )
        dao.save(entry)
        assertEquals(0, dao.setStatus(sessionA.userId, sessionA.workspaceId, "doc", 1, OfflineStatus.READY, null, 10, 2))
        assertEquals(1, dao.setStatus(sessionA.userId, sessionA.workspaceId, "doc", 2, OfflineStatus.READY, null, 10, 2))
        assertEquals(OfflineStatus.READY, dao.observeAll(sessionA.userId).first().single().status)
        assertTrue(dao.observeAll(sessionB.userId).first().isEmpty())
    }
}
