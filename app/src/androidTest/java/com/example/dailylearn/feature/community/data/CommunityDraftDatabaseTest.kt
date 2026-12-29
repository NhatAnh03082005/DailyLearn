package com.example.dailylearn.feature.community.data

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.model.StudySession
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class CommunityDraftDatabaseTest {
    @Test
    fun upsertsAndReloadsDraftOnlyForItsOwnerAndWorkspace() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val path = File.createTempFile("community-drafts-", ".db", context.cacheDir).absolutePath
        val owner = StudySession("owner", "Owner", "math", "Math")
        val draft = CommunityDraft(
            "cdraft-001", CommunityDraft.Origin.SOLUTION, CommunityDraft.PostType.SOLUTION, "Quy tắc lũy thừa", 0L,
        )
        var signedInUserId: String? = owner.userId
        suspend fun withInbox(action: suspend (LocalCommunityDraftInbox) -> Unit) {
            val database = Room.databaseBuilder(context, CommunityDraftDatabase::class.java, path).build()
            try {
                action(LocalCommunityDraftInbox(database.drafts()) { signedInUserId })
            } finally {
                database.close()
            }
        }

        try {
            val edited = draft.copy(body = "Giải theo quy tắc lũy thừa", title = "Đạo hàm")
            withInbox { inbox ->
                assertEquals(draft.draftId, inbox.submit(owner, draft))
                assertEquals(draft.draftId, inbox.submit(owner, edited))
                assertError(ErrorCode.INVALID_INPUT) { inbox.submit(owner, edited.copy(body = " ")) }
            }
            withInbox { inbox ->
                assertEquals(edited, inbox.get(owner, draft.draftId))
                assertNull(inbox.get(owner.copy(workspaceId = "physics"), draft.draftId))
                signedInUserId = "another-user"
                assertError(ErrorCode.UNAUTHENTICATED) { inbox.get(owner, draft.draftId) }
                val other = owner.copy(userId = "another-user")
                assertNull(inbox.get(other, draft.draftId))
                inbox.submit(other, draft)
                signedInUserId = owner.userId
                assertEquals(edited, inbox.get(owner, draft.draftId))
                signedInUserId = null
                assertError(ErrorCode.UNAUTHENTICATED) { inbox.submit(owner, draft) }
                assertError(ErrorCode.UNAUTHENTICATED) { inbox.get(owner, draft.draftId) }
            }
        } finally {
            context.deleteDatabase(path)
        }
    }

    private suspend fun assertError(expected: ErrorCode, action: suspend () -> Unit) {
        try {
            action()
            fail("Expected $expected")
        } catch (failure: StudyDataException) {
            assertEquals(expected, failure.code)
        }
    }
}
