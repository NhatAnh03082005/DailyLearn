package com.example.dailylearn.feature.account.reader

import android.content.Context
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.library.LibraryRepository
import com.example.dailylearn.feature.account.offline.OfflineStore
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Opens library documents from the offline copy first, then from a per-account cache, then from Storage. */
internal class LibraryReaderFiles(
    context: Context,
    private val session: StudySession,
    private val library: LibraryRepository,
    private val offline: OfflineStore,
) : ReaderFileSource {
    private val cacheRoot = File(context.applicationContext.cacheDir, "reader/${session.userId}/${session.workspaceId}")

    override suspend fun open(document: ReaderDocument): ReaderFile {
        offline.readyFile(session, document.documentId, document.documentVersion)?.let { return ReaderFile(it, true) }
        val cached = File(cacheRoot, "${document.documentId}-v${document.documentVersion}")
        if (cached.exists() && cached.length() > 0) return ReaderFile(cached, false)
        if (document.storagePath.isBlank()) throw StudyDataException(ErrorCode.NOT_FOUND)
        val partial = File(cacheRoot, cached.name + ".part")
        withContext(Dispatchers.IO) { cacheRoot.mkdirs() }
        try {
            library.download(document.storagePath, partial)
            withContext(Dispatchers.IO) {
                if (!partial.renameTo(cached)) {
                    partial.copyTo(cached, overwrite = true)
                    partial.delete()
                }
            }
        } catch (failure: Exception) {
            partial.delete()
            if (failure is CancellationException) throw failure
            throw failure
        }
        return ReaderFile(cached, false)
    }
}

/** Builds the [ReaderDocument] for a library version, falling back to the offline record when offline. */
internal suspend fun resolveReaderDocument(
    session: StudySession,
    library: LibraryRepository,
    offline: OfflineStore,
    documentId: String,
    version: Int,
): ReaderDocument {
    val record = try {
        library.version(session, documentId, version)
    } catch (canceled: CancellationException) {
        throw canceled
    } catch (_: Exception) {
        null
    }
    if (record != null) {
        return ReaderDocument(documentId, version, record.fileName, record.mimeType, record.storagePath, record.ocrPages)
    }
    val entry = offline.find(session, documentId)?.takeIf { it.documentVersion == version }
        ?: throw StudyDataException(ErrorCode.OFFLINE)
    return ReaderDocument(documentId, version, entry.fileName, entry.mimeType, entry.storagePath)
}
