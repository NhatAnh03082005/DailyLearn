package com.example.dailylearn.feature.assessment

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.Solution
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class AuthenticatedSolveSession(val session: StudySession, val idToken: String)

internal class HttpSolveRepository(
    baseUrl: String,
    private val owner: StudySession,
    private val session: suspend () -> AuthenticatedSolveSession?,
    allowEmulatorHttp: Boolean = false,
    private val currentSession: suspend () -> StudySession? = { session()?.session },
) {
    private val endpoint = URL(baseUrl.trimEnd('/') + "/v1/solve").also {
        require(it.userInfo == null && it.query == null && it.ref == null && it.host.isNotBlank())
        require(it.protocol == "https" ||
            (allowEmulatorHttp && it.protocol == "http" && it.host in setOf("10.0.2.2", "127.0.0.1")))
    }

    suspend fun solve(request: SolveRequest): Solution =
        authorizedRequest(request, endpoint) { readSolution(it, request.documentIds) }

    suspend fun hint(request: SolveRequest): String =
        authorizedRequest(request, URL("$endpoint/hint")) {
            it.strictText("hint").takeIf { hint -> hint.codePointCount(0, hint.length) <= 2_000 }
                ?: throw StudyDataException(ErrorCode.UNAVAILABLE)
        }

    private suspend fun <T> authorizedRequest(request: SolveRequest, url: URL, read: (JSONObject) -> T): T {
        val auth = session() ?: throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        if (auth.session.userId != owner.userId || auth.idToken.isBlank() ||
            auth.idToken.length > 8192 || auth.idToken.any(Char::isWhitespace)
        ) {
            throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        }
        if (auth.session.workspaceId != owner.workspaceId || request.workspaceId != owner.workspaceId) {
            throw StudyDataException(ErrorCode.FORBIDDEN)
        }
        val response = send(request, auth.idToken, url, read)
        val active = currentSession()
        if (active?.userId != owner.userId) throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        if (active.workspaceId != owner.workspaceId) throw StudyDataException(ErrorCode.FORBIDDEN)
        return response
    }

    private suspend fun <T> send(request: SolveRequest, token: String, url: URL, read: (JSONObject) -> T): T = coroutineScope {
        suspendCancellableCoroutine { result ->
            launch(Dispatchers.IO) {
                val connection = url.openConnection() as HttpURLConnection
                result.invokeOnCancellation { connection.disconnect() }
                try {
                    if (!result.isActive) return@launch
                    connection.requestMethod = "POST"
                    connection.instanceFollowRedirects = false
                    connection.connectTimeout = 10_000
                    // The standard gateway budget is 90 seconds, plus authentication and source lookup.
                    connection.readTimeout = 115_000
                    connection.doOutput = true
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    val body = JSONObject().put("workspaceId", request.workspaceId)
                        .put("documentIds", JSONArray(request.documentIds)).put("question", request.question)
                        .toString().toByteArray(Charsets.UTF_8)
                    connection.setFixedLengthStreamingMode(body.size)
                    connection.outputStream.use { it.write(body) }
                    val status = connection.responseCode
                    val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                    val payload = stream?.use {
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(4096)
                        while (true) {
                            val count = it.read(buffer)
                            if (count == -1) break
                            if (output.size() + count > 512_000) throw StudyDataException(ErrorCode.UNAVAILABLE)
                            output.write(buffer, 0, count)
                        }
                        output.toString("UTF-8")
                    }
                    if (status != 200) throw StudyDataException(readError(status, payload))
                    result.resume(read(JSONObject(payload ?: "")))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: StudyDataException) {
                    result.resumeWithException(failure)
                } catch (_: UnknownHostException) {
                    result.resumeWithException(StudyDataException(ErrorCode.OFFLINE))
                } catch (_: NoRouteToHostException) {
                    result.resumeWithException(StudyDataException(ErrorCode.OFFLINE))
                } catch (_: IOException) {
                    result.resumeWithException(StudyDataException(ErrorCode.UNAVAILABLE))
                } catch (_: JSONException) {
                    result.resumeWithException(StudyDataException(ErrorCode.UNAVAILABLE))
                } finally {
                    connection.disconnect()
                }
            }
        }
    }

    private fun readError(status: Int, payload: String?): ErrorCode {
        val name = payload?.let { runCatching { JSONObject(it).getJSONObject("error").getString("code") }.getOrNull() }
        return ErrorCode.entries.find { it.name == name } ?: when (status) {
            400 -> ErrorCode.INVALID_INPUT
            401 -> ErrorCode.UNAUTHENTICATED
            403 -> ErrorCode.FORBIDDEN
            404 -> ErrorCode.NOT_FOUND
            429 -> ErrorCode.QUOTA_EXCEEDED
            else -> ErrorCode.UNAVAILABLE
        }
    }

    private fun readSolution(json: JSONObject, documents: List<String>): Solution {
        val steps = json.getJSONArray("steps")
        val citations = json.getJSONArray("citations")
        if (steps.length() !in 1..30 || citations.length() > 12) throw StudyDataException(ErrorCode.UNAVAILABLE)
        return Solution(
            List(steps.length()) { steps.strictText(it) },
            json.strictText("answer"),
            List(citations.length()) { index ->
                val source = citations.getJSONObject(index)
                val id = source.strictText("documentId")
                val version = source.get("documentVersion") as? Int ?: 0
                val page = source.get("pageNumber") as? Int ?: 0
                if (id !in documents || version < 1 || page < 1) throw StudyDataException(ErrorCode.NOT_FOUND)
                Citation(id, version, page, source.strictText("chunkId"), source.strictText("excerpt"))
            },
        )
    }

    private fun JSONArray.strictText(index: Int) = requiredText(get(index))
    private fun JSONObject.strictText(key: String) = requiredText(get(key))
    private fun requiredText(value: Any): String =
        (value as? String)?.takeIf(String::isNotBlank) ?: throw StudyDataException(ErrorCode.UNAVAILABLE)
}
