package com.example.dailylearn.feature.account.library.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.library.LibraryDocument
import com.example.dailylearn.feature.account.library.LibraryRepository
import com.example.dailylearn.feature.account.library.LibraryValidation
import com.example.dailylearn.feature.account.library.domain.LibrarySearchHit
import com.example.dailylearn.feature.account.library.domain.LibrarySearchMode
import com.example.dailylearn.feature.account.library.domain.LibrarySearchResult
import com.example.dailylearn.feature.account.library.domain.PrivateLibrarySearch
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONException
import org.json.JSONObject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class LibrarySearchAdapter(
    private val owner: StudySession,
    private val library: LibraryRepository,
    private val saved: SavedPageIndex,
    baseUrl: String?,
    allowEmulatorHttp: Boolean,
    private val idToken: suspend () -> String?,
    private val checkSession: () -> Unit,
) : PrivateLibrarySearch {
    private val endpoint = baseUrl?.let { base ->
        URL(base.trimEnd('/') + "/v1/documents/search").also {
            require(it.userInfo == null && it.query == null && it.ref == null && it.host.isNotBlank())
            require(it.protocol == "https" ||
                (allowEmulatorHttp && it.protocol == "http" && it.host in setOf("127.0.0.1", "10.0.2.2")))
        }
    }

    override suspend fun search(query: String, mode: LibrarySearchMode): LibrarySearchResult {
        checkSession()
        val result = if (mode == LibrarySearchMode.OFFLINE) saved.search(query) else searchOnline(query)
        checkSession()
        return result
    }

    private suspend fun searchOnline(query: String): LibrarySearchResult {
        val url = endpoint ?: throw StudyDataException(ErrorCode.UNAVAILABLE)
        val token = idToken()?.takeIf { it.isNotBlank() && it.length <= 8192 && it.none(Char::isWhitespace) }
            ?: throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        val documents = library.observeDocuments(owner).first().filter {
            !it.isDeleted && it.isReadable && it.metadata.mimeType == LibraryValidation.MIME_PDF
        }
        val results = documents.chunked(20).map { batch -> send(url, token, query, batch.associateBy { it.documentId }) }
        val hits = (0 until results.maxOfOrNull { it.hits.size }.orZero()).flatMap { rank ->
            results.mapNotNull { it.hits.getOrNull(rank) }
        }.take(50)
        return LibrarySearchResult(hits, results.sumOf(LibrarySearchResult::missingPages))
    }

    private fun Int?.orZero() = this ?: 0

    private suspend fun send(url: URL, token: String, query: String, documents: Map<String, LibraryDocument>) =
        coroutineScope {
            suspendCancellableCoroutine<LibrarySearchResult> { continuation ->
                launch(Dispatchers.IO) {
                    val connection = url.openConnection() as HttpURLConnection
                    continuation.invokeOnCancellation { connection.disconnect() }
                    try {
                        if (!continuation.isActive) return@launch
                        connection.requestMethod = "POST"
                        connection.instanceFollowRedirects = false
                        connection.connectTimeout = 10_000
                        connection.readTimeout = 90_000
                        connection.doOutput = true
                        connection.setRequestProperty("Authorization", "Bearer $token")
                        connection.setRequestProperty("Content-Type", "application/json")
                        val versions = JSONObject()
                        documents.forEach { (id, document) -> versions.put(id, document.metadata.documentVersion) }
                        val body = JSONObject().put("workspaceId", owner.workspaceId).put("documentVersions", versions)
                            .put("query", query).toString().toByteArray(Charsets.UTF_8)
                        connection.setFixedLengthStreamingMode(body.size)
                        connection.outputStream.use { it.write(body) }
                        val status = connection.responseCode
                        if (status != 200) {
                            throw StudyDataException(when (status) {
                                400 -> ErrorCode.INVALID_INPUT
                                401 -> ErrorCode.UNAUTHENTICATED
                                403 -> ErrorCode.FORBIDDEN
                                404 -> ErrorCode.NOT_FOUND
                                else -> ErrorCode.UNAVAILABLE
                            })
                        }
                        val payload = connection.inputStream.use { stream ->
                            val limit = 128_000
                            val bytes = ByteArray(limit + 1)
                            var offset = 0
                            while (offset < bytes.size) {
                                val count = stream.read(bytes, offset, bytes.size - offset)
                                if (count == -1) break
                                offset += count
                            }
                            if (offset > limit) throw StudyDataException(ErrorCode.UNAVAILABLE)
                            JSONObject(String(bytes, 0, offset, Charsets.UTF_8))
                        }
                        continuation.resume(parse(payload, documents))
                    } catch (canceled: CancellationException) {
                        throw canceled
                    } catch (failure: StudyDataException) {
                        continuation.resumeWithException(failure)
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

    private fun parse(payload: JSONObject, documents: Map<String, LibraryDocument>): LibrarySearchResult {
        val hits = payload.getJSONArray("hits")
        val results = List(hits.length()) { index ->
            val hit = hits.getJSONObject(index)
            val id = hit.getString("documentId")
            val version = hit.getInt("documentVersion")
            val page = hit.getInt("pageNumber")
            val metadata = documents[id]?.metadata ?: throw StudyDataException(ErrorCode.NOT_FOUND)
            if (metadata.documentVersion != version || page !in 1..metadata.pageCount) {
                throw StudyDataException(ErrorCode.NOT_FOUND)
            }
            LibrarySearchHit(id, version, page, metadata.fileName, hit.getString("excerpt"))
        }
        val coverage = payload.getJSONArray("coverage")
        val missing = (0 until coverage.length()).sumOf {
            val document = coverage.getJSONObject(it)
            (document.getInt("pageCount") - document.getJSONArray("indexedPages").length()).coerceAtLeast(0)
        }
        return LibrarySearchResult(results, missing)
    }
}
