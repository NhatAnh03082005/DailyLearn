package com.example.dailylearn.feature.account.library

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.feature.account.reader.TextPages
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copies a picked file into app storage, then checks its type, size and page count. The copy keeps working when
 * the picker's temporary URI permission ends before WorkManager uploads it.
 */
internal class DocumentImporter(context: Context) {
    private val appContext = context.applicationContext

    suspend fun import(uri: Uri): ImportedFile = withContext(Dispatchers.IO) {
        val resolver = appContext.contentResolver
        val displayName = try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } catch (_: Exception) {
            null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "document"
        val mimeType = when {
            resolver.getType(uri) == LibraryValidation.MIME_TEXT ||
                displayName.endsWith(".txt", ignoreCase = true) -> LibraryValidation.MIME_TEXT
            else -> LibraryValidation.MIME_PDF
        }
        val limit = if (mimeType == LibraryValidation.MIME_TEXT) LibraryValidation.MAX_TEXT_BYTES else
            LibraryValidation.MAX_PDF_BYTES
        val file = stagingFile()
        try {
            val input = try {
                resolver.openInputStream(uri)
            } catch (_: SecurityException) {
                null
            } ?: throw StudyDataException(ErrorCode.INVALID_INPUT)
            val size = input.use { source ->
                file.outputStream().use { destination ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val count = source.read(buffer)
                        if (count == -1) break
                        total += count
                        if (total > limit) throw StudyDataException(ErrorCode.INVALID_INPUT)
                        destination.write(buffer, 0, count)
                    }
                    total
                }
            }
            inspect(file, displayName, mimeType, size)
        } catch (failure: Exception) {
            file.delete()
            throw when (failure) {
                is StudyDataException -> failure
                is IOException -> StudyDataException(ErrorCode.INVALID_INPUT)
                else -> failure
            }
        }
    }

    /** Validates a file the app created itself, such as a scanned PDF from F05. */
    suspend fun importLocal(source: File, fileName: String, ocrPages: List<String>): ImportedFile =
        withContext(Dispatchers.IO) {
            val file = stagingFile()
            try {
                val size = source.length()
                if (size !in 1..LibraryValidation.MAX_PDF_BYTES) throw StudyDataException(ErrorCode.INVALID_INPUT)
                source.inputStream().use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var remaining = size
                        while (remaining > 0) {
                            val count = input.read(buffer, 0, minOf(remaining, buffer.size.toLong()).toInt())
                            if (count < 0) throw StudyDataException(ErrorCode.INVALID_INPUT)
                            output.write(buffer, 0, count)
                            remaining -= count
                        }
                        if (input.read() != -1) throw StudyDataException(ErrorCode.INVALID_INPUT)
                    }
                }
                inspect(file, fileName, LibraryValidation.MIME_PDF, file.length()).copy(ocrPages = ocrPages)
            } catch (failure: Exception) {
                file.delete()
                throw failure
            }
        }

    private fun inspect(file: File, displayName: String, mimeType: String, size: Long): ImportedFile {
        if (size == 0L) throw StudyDataException(ErrorCode.INVALID_INPUT)
        val pageCount = if (mimeType == LibraryValidation.MIME_TEXT) textPageCount(file) else pdfPageCount(file)
        if (pageCount !in 1..LibraryValidation.MAX_PAGES) throw StudyDataException(ErrorCode.INVALID_INPUT)
        return ImportedFile(
            file = file,
            fileName = LibraryValidation.safeFileName(displayName, mimeType),
            mimeType = mimeType,
            pageCount = pageCount,
            fileSizeBytes = size,
        )
    }

    private fun stagingFile(): File {
        val directory = File(appContext.filesDir, "import-staging").apply { mkdirs() }
        return File(directory, UUID.randomUUID().toString())
    }

    private fun pdfPageCount(file: File): Int = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { it.pageCount }
        }
    } catch (_: Exception) {
        throw StudyDataException(ErrorCode.INVALID_INPUT)
    }

    private fun textPageCount(file: File): Int {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val text = try {
            decoder.decode(ByteBuffer.wrap(file.readBytes())).toString()
        } catch (_: CharacterCodingException) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        return TextPages.paginate(text).size
    }
}
