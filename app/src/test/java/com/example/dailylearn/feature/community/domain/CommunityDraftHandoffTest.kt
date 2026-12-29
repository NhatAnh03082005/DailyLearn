package com.example.dailylearn.feature.community.domain

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CommunityDraftHandoffTest {
    private val owner = StudySession("owner", "Owner", "math", "Math")
    private val candidate = CommunityDraft(
        "reviewed-001", CommunityDraft.Origin.SOLUTION, CommunityDraft.PostType.SOLUTION,
        "Only the reviewed solution text.", 10L,
    )

    @Test
    fun sendsReviewedTextAndKeepsIdOnRetry() = runBlocking {
        val inbox = RecordingInbox()
        repeat(2) {
            assertEquals(candidate.draftId, submitReviewedCommunityDraft(owner, candidate, inbox) { owner })
        }
        assertEquals(listOf(candidate), inbox.drafts.values.toList())
    }

    @Test
    fun rejectsGuestAndPrivateMaterialBeforeCallingInbox() = runBlocking {
        val inbox = RecordingInbox()
        assertError(ErrorCode.UNAUTHENTICATED) { submitReviewedCommunityDraft(owner, candidate, inbox) { null } }
        assertError(ErrorCode.INVALID_INPUT) {
            submitReviewedCommunityDraft(owner, candidate.copy(body = "file:///private.pdf"), inbox) { owner }
        }
        assertTrue(inbox.drafts.isEmpty())
    }

    @Test
    fun refusesNavigationIdWhenAccountOrWorkspaceChangesDuringSubmit() = runBlocking {
        val otherScopes = listOf(owner.copy(userId = "other"), owner.copy(workspaceId = "other"))
        otherScopes.forEach { different ->
            var current = owner
            val inbox = RecordingInbox { current = different }
            assertError(ErrorCode.UNAUTHENTICATED) {
                submitReviewedCommunityDraft(owner, candidate, inbox) { current }
            }
        }
    }

    private suspend fun assertError(expected: ErrorCode, action: suspend () -> Unit) {
        try {
            action()
            fail("Expected $expected")
        } catch (error: StudyDataException) {
            assertEquals(expected, error.code)
        }
    }

    private class RecordingInbox(private val onSubmit: () -> Unit = {}) : CommunityDraftInbox {
        val drafts = mutableMapOf<Pair<String, String>, CommunityDraft>()

        override suspend fun submit(session: StudySession, draft: CommunityDraft): String {
            drafts[session.userId to draft.draftId] = draft
            onSubmit()
            return draft.draftId
        }

        override suspend fun get(session: StudySession, draftId: String): CommunityDraft? =
            drafts[session.userId to draftId]
    }
}
