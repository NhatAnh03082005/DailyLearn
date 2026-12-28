package com.example.dailylearn.feature.account.library.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.feature.account.library.domain.PrivateLibraryIndex
import org.json.JSONObject

internal class PrivateLibraryIndexAdapter(
    private val workspaceId: String,
    private val http: PrivateDocumentHttp,
) : PrivateLibraryIndex {
    override suspend fun prepare(document: DocumentMetadata) {
        if (document.workspaceId != workspaceId) throw StudyDataException(ErrorCode.FORBIDDEN)
        val request = JSONObject().put("workspaceId", workspaceId)
            .put("documentId", document.documentId).put("documentVersion", document.documentVersion)
        val result = http.post("index", request, http.authenticate())
        val coverage = result.getJSONObject("coverage")
        if (coverage.getString("documentId") != document.documentId
            || coverage.getInt("documentVersion") != document.documentVersion) {
            throw StudyDataException(ErrorCode.NOT_FOUND)
        }
        if (result.getString("indexStatus") != "READY") throw StudyDataException(ErrorCode.UNAVAILABLE)
    }
}
