package com.example.dailylearn.feature.community.domain

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.model.StudySession

/** C3 transfers reviewed text to the private inbox and returns an ID for navigation. */
internal suspend fun submitReviewedCommunityDraft(
    session: StudySession,
    reviewedDraft: CommunityDraft,
    inbox: CommunityDraftInbox,
    activeSession: () -> StudySession?,
): String {
    fun requireSameScope() {
        val active = activeSession()
        if (session.userId.isBlank() || active?.userId != session.userId || active.workspaceId != session.workspaceId) {
            throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        }
    }
    requireSameScope()
    if (!CommunityDraftValidation.isShareable(reviewedDraft)) throw StudyDataException(ErrorCode.INVALID_INPUT)
    val storedId = inbox.submit(session, reviewedDraft)
    requireSameScope()
    if (storedId != reviewedDraft.draftId) throw StudyDataException(ErrorCode.UNAVAILABLE)
    return storedId
}
