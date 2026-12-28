package com.example.dailylearn.feature.account.reader.domain

internal data class ReaderNotePage(
    val userId: String,
    val workspaceId: String,
    val documentId: String,
    val documentVersion: Int,
    val pageNumber: Int,
)

internal interface ReaderNotes {
    suspend fun load(page: ReaderNotePage): String?
    suspend fun save(page: ReaderNotePage, text: String)
    suspend fun delete(page: ReaderNotePage)
}
