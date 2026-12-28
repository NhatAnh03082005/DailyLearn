package com.example.dailylearn.feature.account.library.domain

internal enum class LibrarySearchMode { OFFLINE, ONLINE }

internal data class LibrarySearchHit(
    val documentId: String,
    val version: Int,
    val page: Int,
    val title: String,
    val excerpt: String,
)

internal data class LibrarySearchResult(
    val hits: List<LibrarySearchHit>,
    val missingPages: Int,
)

internal fun interface PrivateLibrarySearch {
    suspend fun search(query: String, mode: LibrarySearchMode): LibrarySearchResult
}
