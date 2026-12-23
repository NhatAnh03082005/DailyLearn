package com.example.dailylearn.feature.community

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityValidationTest {
    @Test
    fun validatesPostAndCommentBounds() {
        assertTrue(CommunityValidation.isValidPost("Cách tính đạo hàm", "Cho mình hỏi bước 2.", CommunitySubjects.DERIVATIVES))
        assertFalse(CommunityValidation.isValidPost("Hi", "Body is valid enough", CommunitySubjects.DERIVATIVES))
        assertFalse(CommunityValidation.isValidPost("Valid title", "No", CommunitySubjects.DERIVATIVES))
        assertFalse(CommunityValidation.isValidPost("Valid title", "Valid body", ""))
        assertTrue(CommunityValidation.isValidComment("Hay quá!"))
        assertFalse(CommunityValidation.isValidComment("   "))
    }

    @Test
    fun publicShareTextIncludesOnlyPublicFields() {
        val post = CommunityPost(
            id = "p1",
            subject = CommunitySubjects.DERIVATIVES,
            title = "Đạo hàm của x²",
            body = "Áp dụng quy tắc lũy thừa như thế nào?",
            authorId = "private-uid-123",
            authorName = "Việt",
            createdAtMillis = 1L,
            updatedAtMillis = 1L,
            isResolved = false,
            likeCount = 2,
            isLikedByMe = false,
            commentCount = 1,
        )
        val text = CommunityValidation.buildPublicShareText(post)
        assertEquals(
            "[DailyLearn · Đạo hàm] Đạo hàm của x²\n\nÁp dụng quy tắc lũy thừa như thế nào?",
            text,
        )
        assertFalse(text.contains("private-uid-123"))
        assertFalse(text.contains(".pdf"))
    }
}
