package com.example.dailylearn.core.model

/** Guests stay on the device. Read the kind from here; never infer it from the ID (C1). */
enum class ProfileKind { ACCOUNT, GUEST }

data class StudySession(
    val userId: String,
    val displayName: String,
    val workspaceId: String,
    val workspaceName: String,
    val profileKind: ProfileKind = ProfileKind.ACCOUNT,
)

enum class UploadStatus { QUEUED, UPLOADING, UPLOADED, FAILED }

enum class IndexStatus { PENDING, INDEXING, READY, FAILED, STALE }

data class DocumentMetadata(
    val documentId: String,
    val workspaceId: String,
    val documentVersion: Int,
    val fileName: String,
    val mimeType: String,
    val storagePath: String,
    val pageCount: Int,
    val uploadStatus: UploadStatus,
    val indexStatus: IndexStatus,
)

data class Citation(
    val documentId: String,
    val documentVersion: Int,
    val pageNumber: Int,
    val chunkId: String,
    val excerpt: String,
)

fun DocumentMetadata.canResolve(citation: Citation): Boolean =
    documentId == citation.documentId && citation.documentVersion in 1..documentVersion &&
        citation.pageNumber > 0 &&
        (citation.documentVersion < documentVersion || citation.pageNumber <= pageCount)

data class ReviewCard(
    val cardId: String,
    val question: String,
    val answer: String,
    val citation: Citation,
)

data class QuotaSnapshot(
    val workspaceId: String,
    val aiRequestsRemaining: Int,
    val storageBytesUsed: Long,
)

enum class DeviceSessionStatus { ACTIVE, REVOKED }

data class DeviceSession(
    val deviceId: String,
    val deviceName: String,
    val status: DeviceSessionStatus,
)
