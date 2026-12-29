package com.example.dailylearn.core.domain.model.community

/** C3 draft containing user-selected text and optional composer fields. Time is epoch milliseconds. */
data class CommunityDraft(
    val draftId: String,
    val origin: Origin,
    val postType: PostType,
    val body: String,
    val createdAtMillis: Long,
    val title: String? = null,
    val subject: String? = null,
) {
    enum class Origin { SOLUTION, WRONG_ANSWER }

    enum class PostType { QUESTION, SOLUTION }
}
