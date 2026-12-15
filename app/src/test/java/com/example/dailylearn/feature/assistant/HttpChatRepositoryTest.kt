package com.example.dailylearn.feature.assistant

import org.junit.Assert.assertThrows
import org.junit.Test

class HttpChatRepositoryTest {

    @Test
    fun cleartextNeedsExplicitLocalFlag() {
        assertThrows(IllegalArgumentException::class.java) {
            HttpChatRepository("http://127.0.0.1:8081")
        }
        assertThrows(IllegalArgumentException::class.java) {
            HttpChatRepository("http://example.invalid", allowLocalHttp = true)
        }
        HttpChatRepository("https://example.invalid")
        HttpChatRepository("http://10.0.2.2:8081", allowLocalHttp = true)
    }
}
