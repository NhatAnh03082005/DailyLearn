package com.example.dailylearn.feature.community.domain

import com.example.dailylearn.core.domain.model.community.CommunityDraft
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityDraftValidationTest {
    private val draft = CommunityDraft(
        "cdraft-001", CommunityDraft.Origin.SOLUTION, CommunityDraft.PostType.SOLUTION, "Áp dụng quy tắc lũy thừa.", 0L,
    )

    @Test
    fun acceptsSchemaV1WithOptionalFieldsAbsent() {
        assertTrue(CommunityDraftValidation.isShareable(draft))
        assertTrue(CommunityDraftValidation.isValidId("x".repeat(128)))
    }

    @Test
    fun rejectsBlankContentInvalidMetadataAndPrivateLocations() {
        assertFalse(CommunityDraftValidation.isShareable(draft.copy(draftId = "outside/id")))
        assertFalse(CommunityDraftValidation.isShareable(draft.copy(draftId = "id\n")))
        assertFalse(CommunityDraftValidation.isShareable(draft.copy(draftId = "x".repeat(129))))
        assertFalse(CommunityDraftValidation.isShareable(draft.copy(createdAtMillis = -1)))
        assertFalse(CommunityDraftValidation.isShareable(draft.copy(body = "  ")))
        assertFalse(CommunityDraftValidation.isShareable(draft.copy(subject = "")))
        assertFalse(CommunityDraftValidation.isShareable(draft.copy(body = "See gs://bucket/private.pdf")))
        assertFalse(CommunityDraftValidation.isShareable(draft.copy(title = "file:///data/private.pdf")))
        assertFalse(CommunityDraftValidation.isShareable(draft.copy(subject = "users/uid/workspaces/ws/documents/pdf")))
        assertFalse(CommunityDraftValidation.isShareable(draft.copy(body = "https://storage.googleapis.com/b/p")))
    }
}
