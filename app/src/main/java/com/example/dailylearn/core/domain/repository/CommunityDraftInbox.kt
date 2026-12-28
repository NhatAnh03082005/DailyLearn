package com.example.dailylearn.core.domain.repository

import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.model.StudySession

/** C3 inbox for private drafts. Drafts are owned by the active signed-in session. */
interface CommunityDraftInbox {
    /** Stores or replaces the draft and returns its ID. May fail with UNAUTHENTICATED or INVALID_INPUT. */
    suspend fun submit(session: StudySession, draft: CommunityDraft): String

    /** Returns the current session's draft or null if absent. May fail with UNAUTHENTICATED or INVALID_INPUT. */
    suspend fun get(session: StudySession, draftId: String): CommunityDraft?
}
