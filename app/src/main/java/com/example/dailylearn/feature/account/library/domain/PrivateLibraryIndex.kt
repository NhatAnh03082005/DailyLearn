package com.example.dailylearn.feature.account.library.domain

import com.example.dailylearn.core.model.DocumentMetadata

internal fun interface PrivateLibraryIndex {
    suspend fun prepare(document: DocumentMetadata)
}
