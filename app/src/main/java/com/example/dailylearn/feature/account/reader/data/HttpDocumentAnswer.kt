package com.example.dailylearn.feature.account.reader.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.feature.account.reader.domain.DocumentAnswerEvent
import com.example.dailylearn.feature.account.reader.domain.DocumentAnswerMode
import com.example.dailylearn.feature.account.reader.domain.DocumentAnswerRepository
import com.example.dailylearn.core.domain.repository.FlashcardDraft
import com.example.dailylearn.core.domain.repository.FlashcardDraftBatch
import com.example.dailylearn.core.domain.repository.FlashcardDraftOrigin
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class HttpDocumentAnswer(
    baseUrl: String,
    private val workspace: String,
    private val document: String,
    private val version: Int,
    private val lang: String,
    allowEmulatorHttp: Boolean,
    private val token: suspend () -> String?,
    private val checkScope: () -> Unit,
) : DocumentAnswerRepository {
    private val api = baseUrl.trimEnd('/') + "/v1/documents"
    private val url = URL("$api/answer").also {
        require(it.userInfo == null && it.query == null && it.ref == null && it.host.isNotBlank())
        require(it.protocol == "https" ||
            (allowEmulatorHttp && it.protocol == "http" && it.host in setOf("127.0.0.1", "10.0.2.2")))
    }

    private suspend fun authenticatedToken(): String =
        token()?.takeIf { it.isNotBlank() && it.length <= 8192 && it.none(Char::isWhitespace) }
            ?: throw StudyDataException(ErrorCode.UNAUTHENTICATED)

    private fun documentBody(): JSONObject = JSONObject().put("workspaceId", workspace)
        .put("documentVersions", JSONObject().put(document, version)).put("language", lang)
        .put("allowProviderProcessing", true)

    override fun answer(question: String, mode: DocumentAnswerMode): Flow<DocumentAnswerEvent> = callbackFlow {
        val idToken = authenticatedToken()
        val connection = url.openConnection() as HttpURLConnection
        val request = launch(Dispatchers.IO) {
            try {
                checkScope()
                post(connection, idToken, "text/event-stream",
                    documentBody().put("kind", mode.wireValue).put("question", question))
                if (connection.contentType?.startsWith("text/event-stream") != true) {
                    throw StudyDataException(ErrorCode.UNAVAILABLE)
                }
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    var type = ""
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.length > 256_000) throw StudyDataException(ErrorCode.UNAVAILABLE)
                        if (line.startsWith("event: ")) type = line.substringAfter(": ")
                        if (!line.startsWith("data: ")) continue
                        val value = JSONObject(line.substringAfter(": "))
                        checkScope()
                        when (type) {
                            "delta" -> send(DocumentAnswerEvent.Delta(value.getString("text")))
                            "done" -> {
                                send(parse(value))
                                close()
                                return@launch
                            }
                            "error" -> {
                                val code = ErrorCode.entries.firstOrNull { it.name == value.optString("code") }
                                throw StudyDataException(code ?: ErrorCode.UNAVAILABLE)
                            }
                        }
                    }
                }
                close(StudyDataException(ErrorCode.UNAVAILABLE))
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (error: StudyDataException) {
                close(error)
            } catch (_: UnknownHostException) {
                close(StudyDataException(ErrorCode.OFFLINE))
            } catch (_: IOException) {
                close(StudyDataException(ErrorCode.UNAVAILABLE))
            } catch (_: JSONException) {
                close(StudyDataException(ErrorCode.UNAVAILABLE))
            } finally {
                connection.disconnect()
            }
        }
        awaitClose {
            connection.disconnect()
            request.cancel()
        }
    }

    override suspend fun flashcardDrafts(focus: String): FlashcardDraftBatch = coroutineScope {
        val idToken = authenticatedToken()
        suspendCancellableCoroutine { continuation ->
            launch(Dispatchers.IO) {
                val connection = URL("$api/flashcard-drafts").openConnection() as HttpURLConnection
                continuation.invokeOnCancellation { connection.disconnect() }
                try {
                    if (!continuation.isActive) return@launch
                    checkScope()
                    post(connection, idToken, "application/json", documentBody().put("focus", focus))
                    val bytes = connection.inputStream.use { input ->
                        val result = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(4096)
                        while (true) {
                            val count = input.read(buffer)
                            if (count == -1) break
                            if (result.size() + count > 256_000) throw StudyDataException(ErrorCode.UNAVAILABLE)
                            result.write(buffer, 0, count)
                        }
                        result.toString("UTF-8")
                    }
                    checkScope()
                    continuation.resume(parseDrafts(JSONObject(bytes)))
                } catch (canceled: CancellationException) {
                    throw canceled
                } catch (error: StudyDataException) {
                    continuation.resumeWithException(error)
                } catch (_: UnknownHostException) {
                    continuation.resumeWithException(StudyDataException(ErrorCode.OFFLINE))
                } catch (_: IOException) {
                    continuation.resumeWithException(StudyDataException(ErrorCode.UNAVAILABLE))
                } catch (_: JSONException) {
                    continuation.resumeWithException(StudyDataException(ErrorCode.UNAVAILABLE))
                } finally {
                    connection.disconnect()
                }
            }
        }
    }

    private fun post(connection: HttpURLConnection, token: String, accept: String, request: JSONObject) {
        connection.requestMethod = "POST"
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 10_000
        connection.readTimeout = 115_000
        connection.doOutput = true
        connection.setRequestProperty("Authorization", "Bearer $token")
        connection.setRequestProperty("Content-Type", "application/json")
        connection.setRequestProperty("Accept", accept)
        val bytes = request.toString().toByteArray(Charsets.UTF_8)
        connection.setFixedLengthStreamingMode(bytes.size)
        connection.outputStream.use { it.write(bytes) }
        if (connection.responseCode != 200) throw StudyDataException(httpError(connection.responseCode))
    }

    private fun parseDrafts(body: JSONObject): FlashcardDraftBatch {
        val drafts = body.getJSONArray("drafts")
        val batchId = body.getString("batchId")
        val createdAt = body.getLong("createdAtMillis")
        if (body.getInt("schemaVersion") != 1 || body.getString("origin") != "DOCUMENT" || drafts.length() != 10
            || batchId.isBlank() || createdAt < 0) {
            throw StudyDataException(ErrorCode.UNAVAILABLE)
        }
        val cards = List(drafts.length()) { index ->
            val draft = drafts.getJSONObject(index)
            val refs = draft.getJSONArray("citations")
            if (refs.length() == 0) throw StudyDataException(ErrorCode.NOT_FOUND)
            FlashcardDraft(draft.getString("draftId"), draft.getString("question"), draft.getString("answer"),
                List(refs.length()) { cite -> citation(refs.getJSONObject(cite), Int.MAX_VALUE) })
        }
        if (cards.any { it.draftId.isBlank() || it.question.isBlank() || it.answer.isBlank() }
            || cards.map(FlashcardDraft::draftId).toSet().size != cards.size) {
            throw StudyDataException(ErrorCode.UNAVAILABLE)
        }
        return FlashcardDraftBatch(batchId, FlashcardDraftOrigin.DOCUMENT, createdAt, cards)
    }

    private fun citation(item: JSONObject, pages: Int): Citation {
        val page = item.getInt("pageNumber")
        if (item.getString("documentId") != document || item.getInt("documentVersion") != version || page !in 1..pages) {
            throw StudyDataException(ErrorCode.NOT_FOUND)
        }
        return Citation(document, version, page, item.getString("chunkId"), item.getString("excerpt"))
    }

    private fun parse(value: JSONObject): DocumentAnswerEvent.Done {
        val coverage = value.getJSONArray("coverage")
        if (coverage.length() != 1) throw StudyDataException(ErrorCode.NOT_FOUND)
        val metadata = coverage.getJSONObject(0)
        val pages = metadata.getInt("pageCount")
        if (metadata.getString("documentId") != document || metadata.getInt("documentVersion") != version || pages < 1) {
            throw StudyDataException(ErrorCode.NOT_FOUND)
        }
        val refs = value.getJSONArray("citations")
        val citations = List(refs.length()) { index -> citation(refs.getJSONObject(index), pages) }
        fun sourcePages(name: String): List<Int> {
            val selected = value.getJSONObject(name).optJSONArray(document) ?: JSONArray()
            return List(selected.length(), selected::getInt).also {
                if (it.any { page -> page !in 1..pages }) throw StudyDataException(ErrorCode.NOT_FOUND)
            }
        }
        return DocumentAnswerEvent.Done(citations, sourcePages("providedPages"), sourcePages("citedPages"),
            (pages - metadata.getJSONArray("indexedPages").length()).coerceAtLeast(0))
    }

    private fun httpError(code: Int): ErrorCode = when (code) {
        400 -> ErrorCode.INVALID_INPUT
        401 -> ErrorCode.UNAUTHENTICATED
        403 -> ErrorCode.FORBIDDEN
        404 -> ErrorCode.NOT_FOUND
        429 -> ErrorCode.QUOTA_EXCEEDED
        else -> ErrorCode.UNAVAILABLE
    }
}
