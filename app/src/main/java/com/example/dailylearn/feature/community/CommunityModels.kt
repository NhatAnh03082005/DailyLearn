package com.example.dailylearn.feature.community

internal object CommunitySubjects {
    const val DERIVATIVES = "Đạo hàm"
    const val LIMITS = "Giới hạn"
    const val INTEGRALS = "Tích phân"
    const val OTHER = "Khác"

    val ALL = listOf(DERIVATIVES, LIMITS, INTEGRALS, OTHER)
}

internal data class CommunityActor(
    val userId: String,
    val displayName: String,
    val isGuest: Boolean,
)

internal data class CommunityPost(
    val id: String,
    val subject: String,
    val title: String,
    val body: String,
    val authorId: String,
    val authorName: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val isResolved: Boolean,
    val likeCount: Int,
    val isLikedByMe: Boolean,
    val commentCount: Int,
)

internal data class CommunityComment(
    val id: String,
    val postId: String,
    val authorId: String,
    val authorName: String,
    val body: String,
    val createdAtMillis: Long,
)

internal enum class CommunityReportTarget { POST, COMMENT }

internal object CommunityValidation {
    const val TITLE_MIN = 5
    const val TITLE_MAX = 120
    const val BODY_MIN = 5
    const val BODY_MAX = 2_000
    const val COMMENT_MAX = 1_000

    fun isValidPost(title: String, body: String, subject: String): Boolean {
        val t = title.trim()
        val b = body.trim()
        return subject.isNotBlank() &&
            t.length in TITLE_MIN..TITLE_MAX &&
            b.length in BODY_MIN..BODY_MAX
    }

    fun isValidComment(body: String): Boolean = body.trim().length in 1..COMMENT_MAX

    /** Builds public-only share text; private PDF paths and citations are never included. */
    fun buildPublicShareText(post: CommunityPost): String = buildString {
        append("[DailyLearn · ")
        append(post.subject)
        append("] ")
        append(post.title.trim())
        append("\n\n")
        append(post.body.trim())
    }
}
