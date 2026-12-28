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
import kotlinx.coroutines.flow.first
import org.json.JSONObject

internal class LibrarySearchAdapter(
    private val owner: StudySession,
    private val library: LibraryRepository,
    private val saved: SavedPageIndex,
    baseUrl: String?,
    allowEmulatorHttp: Boolean,
    idToken: suspend () -> String?,
    private val checkSession: () -> Unit,
) : PrivateLibrarySearch {
    private val http = PrivateDocumentHttp(baseUrl, allowEmulatorHttp, idToken, checkSession)

    override suspend fun search(query: String, mode: LibrarySearchMode): LibrarySearchResult {
        checkSession()
        val result = if (mode == LibrarySearchMode.OFFLINE) saved.search(query) else searchOnline(query)
        checkSession()
        return result
    }

    private suspend fun searchOnline(query: String): LibrarySearchResult {
        val token = http.authenticate()
        val documents = library.observeDocuments(owner).first().filter {
            !it.isDeleted && it.isReadable && it.metadata.mimeType == LibraryValidation.MIME_PDF
        }
        val results = documents.chunked(20).map { batch ->
            val versions = JSONObject()
            batch.forEach { versions.put(it.documentId, it.metadata.documentVersion) }
            val body = JSONObject().put("workspaceId", owner.workspaceId).put("documentVersions", versions)
                .put("query", query)
            parse(http.post("search", body, token), batch.associateBy { it.documentId })
        }
        val hits = (0 until results.maxOfOrNull { it.hits.size }.orZero()).flatMap { rank ->
            results.mapNotNull { it.hits.getOrNull(rank) }
        }.take(50)
        return LibrarySearchResult(hits, results.sumOf(LibrarySearchResult::missingPages))
    }

    private fun Int?.orZero() = this ?: 0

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
