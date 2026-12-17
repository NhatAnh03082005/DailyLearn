package com.example.dailylearn.debug

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.KnowledgeRepository
import com.example.dailylearn.core.data.SearchRequest
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.feature.knowledge.GeneratedSummary
import com.example.dailylearn.feature.knowledge.SummaryGateway
import com.example.dailylearn.feature.knowledge.SummarySegment
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.schedulers.Schedulers
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.rx3.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal class SeminarSearchRepository : KnowledgeRepository, SummaryGateway {
    override suspend fun search(request: SearchRequest): List<Citation> =
        Single.fromCallable {
            // Keep transport failures in the result if the caller cancels while I/O is running.
            try {
                val body = JSONObject()
                    .put("workspaceId", request.workspaceId)
                    .put("documentIds", JSONArray(request.documentIds))
                    .put("query", request.query)
                    .toString().toByteArray(Charsets.UTF_8)
                Result.success(request("/v1/search", configure = { connection ->
                    connection.post("application/json; charset=utf-8", body.size.toLong())
                    connection.outputStream.use { it.write(body) }
                }) { response ->
                    val results = JSONArray(response.readText())
                    List(results.length()) { results.getJSONObject(it).citation() }
                })
            } catch (failure: StudyDataException) {
                Result.failure(failure)
            }
        }.subscribeOn(Schedulers.io()).await().getOrThrow()

    suspend fun uploads(workspaceId: String): List<DocumentMetadata> = withContext(Dispatchers.IO) {
        request(documentsPath(workspaceId)) { response ->
            val documents = JSONArray(response.readText())
            List(documents.length()) { documents.getJSONObject(it).documentMetadata() }
        }
    }

    override suspend fun generate(
        documentId: String, documentVersion: Int, workspaceId: String, length: String, language: String,
    ): GeneratedSummary = withContext(Dispatchers.IO) {
        val body = JSONObject().put("workspaceId", workspaceId).put("documentId", documentId)
            .put("documentVersion", documentVersion).put("length", length).put("language", language)
            .toString().toByteArray(Charsets.UTF_8)
        request("/v1/summary", readTimeout = 120_000, configure = { connection ->
            connection.post("application/json; charset=utf-8", body.size.toLong())
            connection.outputStream.use { it.write(body) }
        }) { input ->
            val result = JSONObject(input.readText())
            val responseId = result.getString("documentId")
            val responseVersion = result.getInt("documentVersion")
            require(responseId == documentId && responseVersion == documentVersion)
            val array = result.getJSONArray("segments")
            require(array.length() in 1..30)
            val segments = List(array.length()) { index ->
                val item = array.getJSONObject(index)
                val citations = item.getJSONArray("citations")
                require(citations.length() > 0)
                val text = item.getString("text")
                require(text.isNotBlank())
                val sources = List(citations.length()) { citations.getJSONObject(it).citation() }
                require(sources.all {
                    it.documentId == documentId && it.documentVersion == documentVersion &&
                        it.pageNumber > 0 && it.chunkId.isNotBlank()
                })
                SummarySegment(text, sources)
            }
            GeneratedSummary(responseId, responseVersion, segments)
        }
    }

    suspend fun upload(
        context: Context, workspaceId: String, uri: Uri, replacing: DocumentMetadata? = null,
    ): DocumentMetadata =
        withContext(Dispatchers.IO) {
            val file = File.createTempFile("upload-", ".pdf", context.cacheDir)
            try {
                val resolver = context.contentResolver
                val fileName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                    ?: uri.lastPathSegment?.substringAfterLast('/') ?: "document.pdf"
                val input = resolver.openInputStream(uri) ?: throw StudyDataException(ErrorCode.INVALID_INPUT)
                input.use { source ->
                    file.outputStream().use { destination ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var total = 0
                        while (true) {
                            val count = source.read(buffer)
                            if (count == -1) break
                            total += count
                            if (total > MAX_PDF_BYTES) throw StudyDataException(ErrorCode.INVALID_INPUT)
                            destination.write(buffer, 0, count)
                        }
                    }
                }
                val path = if (replacing == null) {
                    documentsPath(workspaceId) + "&fileName=" + Uri.encode(fileName)
                } else {
                    "/v1/documents/${Uri.encode(replacing.documentId)}/versions/${replacing.documentVersion}" +
                        "?workspaceId=${Uri.encode(workspaceId)}&fileName=${Uri.encode(fileName)}"
                }
                request(path, readTimeout = 120_000, configure = { connection ->
                    connection.sendBody(if (replacing == null) "POST" else "PUT", "application/pdf", file.length())
                    file.inputStream().use { source -> connection.outputStream.use { source.copyTo(it) } }
                }) { JSONObject(it.readText()).documentMetadata() }
            } catch (_: IOException) {
                throw StudyDataException(ErrorCode.UNAVAILABLE)
            } catch (_: SecurityException) {
                throw StudyDataException(ErrorCode.INVALID_INPUT)
            } finally {
                file.delete()
            }
        }

    suspend fun version(documentId: String, version: Int, workspaceId: String): DocumentMetadata =
        withContext(Dispatchers.IO) {
            val path = "/v1/documents/${Uri.encode(documentId)}/versions/$version" +
                "?workspaceId=${Uri.encode(workspaceId)}"
            request(path) { input ->
                val metadata = JSONObject(input.readText()).documentMetadata()
                require(metadata.documentId == documentId && metadata.documentVersion == version &&
                    metadata.workspaceId == workspaceId && metadata.pageCount > 0)
                metadata
            }
        }

    fun download(document: DocumentMetadata, destination: File) {
        val path = "/v1/documents/${Uri.encode(document.documentId)}/versions/${document.documentVersion}/pdf" +
            "?workspaceId=${Uri.encode(document.workspaceId)}"
        request(path) { response -> destination.outputStream().use { response.copyTo(it) } }
    }

    suspend fun setIndexed(document: DocumentMetadata, indexed: Boolean): DocumentMetadata =
        withContext(Dispatchers.IO) {
            val path = "/v1/documents/${Uri.encode(document.documentId)}/versions/${document.documentVersion}/index" +
                "?workspaceId=${Uri.encode(document.workspaceId)}"
            request(path, readTimeout = 120_000, configure = { connection ->
                connection.requestMethod = if (indexed) "POST" else "DELETE"
            }) { JSONObject(it.readText()).documentMetadata() }
        }

    private fun documentsPath(workspaceId: String) = "/v1/documents?workspaceId=${Uri.encode(workspaceId)}"

    private fun <T> request(
        path: String,
        readTimeout: Int = 5_000,
        configure: (HttpURLConnection) -> Unit = {},
        read: (InputStream) -> T,
    ): T {
        val connection = URI.create("http://127.0.0.1:8081$path")
            .toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 3_000
            connection.readTimeout = readTimeout
            configure(connection)

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                val error = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                val code = error?.let { JSONObject(it).getJSONObject("error").getString("code") }
                throw StudyDataException(ErrorCode.entries.firstOrNull { it.name == code }
                    ?: ErrorCode.UNAVAILABLE)
            }
            return connection.inputStream.use(read)
        } catch (_: ConnectException) {
            throw StudyDataException(ErrorCode.OFFLINE)
        } catch (_: NoRouteToHostException) {
            throw StudyDataException(ErrorCode.OFFLINE)
        } catch (_: IOException) {
            throw StudyDataException(ErrorCode.UNAVAILABLE)
        } catch (_: JSONException) {
            throw StudyDataException(ErrorCode.UNAVAILABLE)
        } catch (_: IllegalArgumentException) {
            throw StudyDataException(ErrorCode.UNAVAILABLE)
        } finally {
            connection.disconnect()
        }
    }

    private fun HttpURLConnection.post(contentType: String, contentLength: Long) {
        sendBody("POST", contentType, contentLength)
    }

    private fun HttpURLConnection.sendBody(method: String, contentType: String, contentLength: Long) {
        requestMethod = method
        doOutput = true
        setRequestProperty("Content-Type", contentType)
        setFixedLengthStreamingMode(contentLength)
    }

    private fun InputStream.readText() = bufferedReader(Charsets.UTF_8).readText()

    private companion object {
        const val MAX_PDF_BYTES = 10 * 1024 * 1024
    }
}
