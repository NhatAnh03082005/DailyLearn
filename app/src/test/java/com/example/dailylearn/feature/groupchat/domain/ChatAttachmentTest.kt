package com.example.dailylearn.feature.groupchat.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatAttachmentTest {
    private val digest = "a".repeat(64)

    @Test fun `accepts trial boundary and rejects unsafe metadata`() {
        val valid = ChatFile("attachment-1", "lecture.pdf", ChatFileType.PDF, CHAT_FILE_TRIAL_MAX_BYTES, digest)
        assertTrue(valid.isValid())
        assertFalse(valid.copy(sizeBytes = CHAT_FILE_TRIAL_MAX_BYTES + 1).isValid())
        assertFalse(valid.copy(sizeBytes = 0).isValid())
        assertFalse(valid.copy(name = "../lecture.pdf").isValid())
        assertFalse(valid.copy(attachmentId = "../other").isValid())
        assertFalse(valid.copy(sha256 = "not-a-digest").isValid())
    }

    @Test fun `signatures must match declared type`() {
        val pdf = "%PDF-1.7".toByteArray()
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
        assertTrue(ChatFileType.PDF.matchesHeader(pdf))
        assertTrue(ChatFileType.PNG.matchesHeader(png))
        assertFalse(ChatFileType.PNG.matchesHeader(pdf))
        assertFalse(ChatFileType.WEBP.matchesHeader("RIFF".toByteArray()))
        assertTrue(ChatFileType.WEBP.matchesHeader("RIFF0000WEBP".toByteArray()))
    }
}
