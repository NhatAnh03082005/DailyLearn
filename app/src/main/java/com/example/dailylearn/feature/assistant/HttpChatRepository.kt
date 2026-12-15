package com.example.dailylearn.feature.assistant

import com.example.dailylearn.core.data.ChatEvent
import com.example.dailylearn.core.data.ChatRequest
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.Citation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.URL
import java.net.UnknownHostException

internal class HttpChatRepository(
    baseUrl: String,
    private val idTokenProvider: suspend () -> String? = { null },
    allowLocalHttp: Boolean = false,
) {
    private val endpoint = URL(baseUrl.trimEnd('/') + "/v1/chat").also {
        require(it.userInfo == null && it.query == null && it.ref == null && it.host.isNotBlank())
        require(
            it.protocol == "https" ||
                (allowLocalHttp && it.protocol == "http" && it.host in LOCAL_HTTP_HOSTS)
        )
    }

    fun chat(request: ChatRequest): Flow<ChatEvent> = flow {
        val token = idTokenProvider()
        if (token != null && (token.isBlank() || token.length > 8192 || token.any(Char::isWhitespace))) {
            throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        }
        val connection = endpoint.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 115_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "text/event-stream")
            if (token != null) {
                connection.setRequestProperty("Authorization", "Bearer $token")
            }

            val bodyJson = JSONObject()
                .put("workspaceId", request.workspaceId)
                .put("documentIds", JSONArray(request.documentIds))
                .put("message", request.message)
            request.conversationId?.let { bodyJson.put("conversationId", it) }
            request.assistantInstructions?.takeIf(String::isNotBlank)?.let {
                bodyJson.put("assistantInstructions", it)
            }
            val bodyBytes = bodyJson.toString().toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(bodyBytes.size)
            connection.outputStream.use { it.write(bodyBytes) }

            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                val payload = connection.errorStream?.use { stream ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    while (true) {
                        val count = stream.read(buffer)
                        if (count == -1 || output.size() + count > 65_536) break
                        output.write(buffer, 0, count)
                    }
                    output.toString("UTF-8")
                }
                throw StudyDataException(parseErrorCode(status, payload))
            }

            var completed = false
            BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use { reader ->
                var eventType = "message"
                val dataLines = mutableListOf<String>()

                suspend fun dispatchEvent() {
                    if (dataLines.isEmpty()) {
                        eventType = "message"
                        return
                    }
                    val payload = dataLines.joinToString("\n")
                    dataLines.clear()
                    val type = eventType
                    eventType = "message"
                    when (type) {
                        "text_delta" -> {
                            val text = JSONObject(payload).optString("text", "")
                            if (text.isNotEmpty()) {
                                emit(ChatEvent.TextDelta(text))
                            }
                        }
                        "completed" -> {
                            val obj = JSONObject(payload)
                            val conversationId = obj.getString("conversationId").takeIf(String::isNotBlank)
                                ?: throw StudyDataException(ErrorCode.UNAVAILABLE)
                            val citationsJson = obj.getJSONArray("citations")
                            val citations = parseCitations(citationsJson, request.documentIds)
                            completed = true
                            emit(ChatEvent.Completed(conversationId, citations))
                        }
                        "error" -> {
                            throw StudyDataException(parseErrorCode(HttpURLConnection.HTTP_INTERNAL_ERROR, payload))
                        }
                    }
                }

                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) {
                        dispatchEvent()
                        if (completed) break
                    } else if (line.startsWith(":")) {
                        continue
                    } else if (line.startsWith("event:")) {
                        eventType = line.removePrefix("event:").trim()
                    } else if (line.startsWith("data:")) {
                        dataLines += line.removePrefix("data:").trimStart()
                    }
                }
                if (!completed && dataLines.isNotEmpty()) {
                    dispatchEvent()
                }
            }
            if (!completed) {
                throw StudyDataException(ErrorCode.UNAVAILABLE)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: StudyDataException) {
            throw failure
        } catch (_: ConnectException) {
            throw StudyDataException(ErrorCode.OFFLINE)
        } catch (_: UnknownHostException) {
            throw StudyDataException(ErrorCode.OFFLINE)
        } catch (_: NoRouteToHostException) {
            throw StudyDataException(ErrorCode.OFFLINE)
        } catch (_: IOException) {
            throw StudyDataException(ErrorCode.UNAVAILABLE)
        } catch (_: JSONException) {
            throw StudyDataException(ErrorCode.UNAVAILABLE)
        } finally {
            connection.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    private fun parseCitations(array: JSONArray, allowedDocIds: List<String>): List<Citation> {
        if (array.length() > 16) throw StudyDataException(ErrorCode.UNAVAILABLE)
        return List(array.length()) { index ->
            val obj = array.getJSONObject(index)
            val documentId = obj.getString("documentId").takeIf(String::isNotBlank)
                ?: throw StudyDataException(ErrorCode.UNAVAILABLE)
            val version = obj.getInt("documentVersion")
            val page = obj.getInt("pageNumber")
            val chunkId = obj.getString("chunkId").takeIf(String::isNotBlank)
                ?: throw StudyDataException(ErrorCode.UNAVAILABLE)
            val excerpt = obj.getString("excerpt").takeIf(String::isNotBlank)
                ?: throw StudyDataException(ErrorCode.UNAVAILABLE)
            if (version < 1 || page < 1 || (allowedDocIds.isNotEmpty() && documentId !in allowedDocIds)) {
                throw StudyDataException(ErrorCode.NOT_FOUND)
            }
            Citation(documentId, version, page, chunkId, excerpt)
        }
    }

    private fun parseErrorCode(status: Int, payload: String?): ErrorCode {
        val codeName = payload?.let {
            runCatching { JSONObject(it).getJSONObject("error").getString("code") }.getOrNull()
        }
        return ErrorCode.entries.firstOrNull { it.name == codeName } ?: when (status) {
            HttpURLConnection.HTTP_BAD_REQUEST -> ErrorCode.INVALID_INPUT
            HttpURLConnection.HTTP_UNAUTHORIZED -> ErrorCode.UNAUTHENTICATED
            HttpURLConnection.HTTP_FORBIDDEN -> ErrorCode.FORBIDDEN
            HttpURLConnection.HTTP_NOT_FOUND -> ErrorCode.NOT_FOUND
            429 -> ErrorCode.QUOTA_EXCEEDED
            HttpURLConnection.HTTP_CONFLICT -> ErrorCode.CONFLICT
            else -> ErrorCode.UNAVAILABLE
        }
    }

    private companion object {
        val LOCAL_HTTP_HOSTS = setOf("10.0.2.2", "127.0.0.1", "localhost")
    }
}
