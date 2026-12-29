package com.example.dailylearn.feature.community.domain

import com.example.dailylearn.core.domain.model.community.CommunityDraft

internal object CommunityDraftValidation {
    private val draftIdPattern = Regex("""[^/\x00-\x1f]{1,128}""")
    private val privateLocation = Regex(
        """gs://|file://|https?://(?:[a-z0-9-]+\.)?(?:firebasestorage|storage)\.googleapis\.com/""" +
            """|users[/\\][^/\\\s]+[/\\]workspaces[/\\][^/\\\s]+""",
        RegexOption.IGNORE_CASE,
    )

    fun isValidId(draftId: String): Boolean = draftIdPattern.matches(draftId)

    // F-CD01: Only public-facing text can be passed from a private draft to the composer or publisher.
    fun isShareable(draft: CommunityDraft): Boolean =
        isValidId(draft.draftId) && draft.createdAtMillis >= 0 &&
            isShareableText(draft.body, draft.title, draft.subject)

    fun isShareableText(body: String, title: String?, subject: String?): Boolean =
        listOfNotNull(body, title, subject).none { it.isBlank() || privateLocation.containsMatchIn(it) }
}
