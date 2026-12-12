package com.example.dailylearn.debug

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.KnowledgeRepository
import com.example.dailylearn.core.data.SearchRequest
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.Citation
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.schedulers.Schedulers
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.URI
import kotlinx.coroutines.rx3.await
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal class SeminarSearchRepository : KnowledgeRepository {
    override suspend fun search(request: SearchRequest): List<Citation> =
        Single.fromCallable {
            // Keep transport failures in the result if the caller cancels while I/O is running.
            try {
                Result.success(fetch(request))
            } catch (failure: StudyDataException) {
                Result.failure(failure)
            }
        }.subscribeOn(Schedulers.io()).await().getOrThrow()

    private fun fetch(request: SearchRequest): List<Citation> {
        val connection = URI.create("http://127.0.0.1:8081/v1/search")
            .toURL().openConnection() as HttpURLConnection
        try {
            val body = JSONObject()
                .put("workspaceId", request.workspaceId)
                .put("documentIds", JSONArray(request.documentIds))
                .put("query", request.query)
                .toString().toByteArray(Charsets.UTF_8)
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 3_000
            connection.readTimeout = 5_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                val error = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                val code = error?.let { JSONObject(it).getJSONObject("error").getString("code") }
                throw StudyDataException(ErrorCode.entries.firstOrNull { it.name == code }
                    ?: ErrorCode.UNAVAILABLE)
            }
            val data = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val results = JSONArray(data)
            return List(results.length()) { results.getJSONObject(it).citation() }
        } catch (_: ConnectException) {
            throw StudyDataException(ErrorCode.OFFLINE)
        } catch (_: NoRouteToHostException) {
            throw StudyDataException(ErrorCode.OFFLINE)
        } catch (_: IOException) {
            throw StudyDataException(ErrorCode.UNAVAILABLE)
        } catch (_: JSONException) {
            throw StudyDataException(ErrorCode.UNAVAILABLE)
        } finally {
            connection.disconnect()
        }
    }
}
