package com.example.dailylearn

import com.example.dailylearn.core.data.ChatEvent
import com.example.dailylearn.core.data.ChatRequest
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.feature.assistant.HttpChatRepository
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.ServerSocket
import kotlin.concurrent.thread

class HttpChatIntegrationTest {
    @Test
    fun streamsSseDeltasAndCompletedCitations() = runBlocking {
        val server = ServerSocket(0)
        val worker = thread {
            server.accept().use { socket ->
                val body = readHttpBody(socket.getInputStream())
                assertTrue(body.contains("\"workspaceId\":\"demo-math\""))
                val sse = buildString {
                    append("event: text_delta\n")
                    append("data: {\"text\":\"Đạo hàm \"}\n\n")
                    append("event: text_delta\n")
                    append("data: {\"text\":\"là tốc độ thay đổi.\"}\n\n")
                    append("event: completed\n")
                    append(
                        "data: {\"conversationId\":\"conv-1\",\"citations\":[{\"documentId\":\"calculus-derivatives\"," +
                            "\"documentVersion\":1,\"pageNumber\":1,\"chunkId\":\"c1\",\"excerpt\":\"Định nghĩa\"}]}\n\n"
                    )
                }.toByteArray(Charsets.UTF_8)
                val headers = (
                    "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: text/event-stream; charset=utf-8\r\n" +
                        "Connection: close\r\n\r\n"
                    ).toByteArray(Charsets.US_ASCII)
                socket.getOutputStream().apply {
                    write(headers)
                    write(sse)
                    flush()
                }
            }
        }
        try {
            val repo = HttpChatRepository("http://127.0.0.1:${server.localPort}", allowLocalHttp = true)
            val events = repo.chat(
                ChatRequest("demo-math", listOf("calculus-derivatives"), "Đạo hàm là gì?")
            ).toList()
            assertEquals(3, events.size)
            assertEquals(ChatEvent.TextDelta("Đạo hàm "), events[0])
            assertEquals(ChatEvent.TextDelta("là tốc độ thay đổi."), events[1])
            val completed = events[2] as ChatEvent.Completed
            assertEquals("conv-1", completed.conversationId)
            assertEquals(1, completed.citations.single().pageNumber)
        } finally {
            server.close()
            worker.join(2_000)
        }
    }

    @Test
    fun mapsHttpAndMidStreamSseErrors() {
        val server = ServerSocket(0)
        val worker = thread {
            repeat(2) { attempt ->
                server.accept().use { socket ->
                    readHttpBody(socket.getInputStream())
                    val responseBytes = if (attempt == 0) {
                        val payload = "{\"error\":{\"code\":\"QUOTA_EXCEEDED\",\"message\":\"limit\"}}"
                        (
                            "HTTP/1.1 429 Too Many Requests\r\n" +
                                "Content-Type: application/json\r\n" +
                                "Content-Length: ${payload.toByteArray().size}\r\n" +
                                "Connection: close\r\n\r\n$payload"
                            ).toByteArray(Charsets.UTF_8)
                    } else {
                        val sse = "event: text_delta\ndata: {\"text\":\"Partial \"}\n\n" +
                            "event: error\ndata: {\"error\":{\"code\":\"UNAVAILABLE\",\"message\":\"dropped\"}}\n\n"
                        (
                            "HTTP/1.1 200 OK\r\n" +
                                "Content-Type: text/event-stream; charset=utf-8\r\n" +
                                "Connection: close\r\n\r\n$sse"
                            ).toByteArray(Charsets.UTF_8)
                    }
                    socket.getOutputStream().apply {
                        write(responseBytes)
                        flush()
                    }
                }
            }
        }
        try {
            val repo = HttpChatRepository("http://127.0.0.1:${server.localPort}", allowLocalHttp = true)
            val request = ChatRequest("demo-math", listOf("calculus-derivatives"), "test")
            val quotaError = assertThrows(StudyDataException::class.java) {
                runBlocking { repo.chat(request).toList() }
            }
            assertEquals(ErrorCode.QUOTA_EXCEEDED, quotaError.code)

            val streamError = assertThrows(StudyDataException::class.java) {
                runBlocking { repo.chat(request).toList() }
            }
            assertEquals(ErrorCode.UNAVAILABLE, streamError.code)
        } finally {
            server.close()
            worker.join(2_000)
        }
    }

    private fun readHttpBody(input: InputStream): String {
        val headerBuffer = ByteArrayOutputStream()
        var matched = 0
        while (matched < 4) {
            val b = input.read()
            if (b == -1) break
            headerBuffer.write(b)
            matched = when {
                (matched == 0 || matched == 2) && b == '\r'.code -> matched + 1
                (matched == 1 || matched == 3) && b == '\n'.code -> matched + 1
                b == '\r'.code -> 1
                else -> 0
            }
        }
        val headers = headerBuffer.toString("US-ASCII")
        val contentLength = headers.lines()
            .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
            ?.substringAfter(":")?.trim()?.toInt() ?: 0
        val bodyBytes = ByteArray(contentLength)
        var offset = 0
        while (offset < contentLength) {
            val count = input.read(bodyBytes, offset, contentLength - offset)
            if (count == -1) break
            offset += count
        }
        return String(bodyBytes, 0, offset, Charsets.UTF_8)
    }
}
