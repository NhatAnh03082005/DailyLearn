package com.example.dailylearn.feature.groupchat.data

import com.example.dailylearn.feature.groupchat.domain.CHAT_FILE_TRIAL_MAX_BYTES
import com.example.dailylearn.feature.groupchat.domain.ChatFileType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChatFileStagingTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test fun `copies valid bytes and computes digest`() {
        val output = temporary.root.resolve("file")
        val result = ChatFileStaging.copy("%PDF-1.7".byteInputStream(), output, "id", "file.pdf", ChatFileType.PDF)
        assertEquals(8, result.sizeBytes)
        assertEquals(64, result.sha256.length)
        assertEquals("%PDF-1.7", output.readText())
    }

    @Test fun `removes partial files on type mismatch and oversized input`() {
        val output = temporary.root.resolve("file")
        assertThrows(IllegalArgumentException::class.java) {
            ChatFileStaging.copy("not a PDF".byteInputStream(), output, "id", "file.pdf", ChatFileType.PDF)
        }
        assertFalse(output.exists())
        val large = ByteArray((CHAT_FILE_TRIAL_MAX_BYTES + 1).toInt())
        assertThrows(IllegalArgumentException::class.java) {
            ChatFileStaging.copy(large.inputStream(), output, "id", "file.pdf", ChatFileType.PDF)
        }
        assertFalse(output.exists())
    }
}
