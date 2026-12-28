package com.example.dailylearn.feature.account.library.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONException
import org.json.JSONObject

internal class PrivateDocumentHttp(
    baseUrl: String?,
    allowEmulatorHttp: Boolean,
    private val idToken: suspend () -> String?,
    private val checkSession: () -> Unit,
) {
    private val root = baseUrl?.let {
        URL(it.trimEnd('/') + "/v1/documents/").also { url ->
            require(url.userInfo == null && url.query == null && url.ref == null && url.host.isNotBlank())
            require(url.protocol == "https" ||
                (allowEmulatorHttp && url.protocol == "http" && url.host in setOf("127.0.0.1", "10.0.2.2")))
        }
    }

    suspend fun authenticate(): String {
        checkSession()
        if (root == null) throw StudyDataException(ErrorCode.UNAVAILABLE)
        return idToken()?.takeIf { it.isNotBlank() && it.length <= 8192 && it.none(Char::isWhitespace) }
            ?: throw StudyDataException(ErrorCode.UNAUTHENTICATED)
    }

    suspend fun post(route: String, body: JSONObject, token: String): JSONObject = coroutineScope {
        val url = URL(root ?: throw StudyDataException(ErrorCode.UNAVAILABLE), route)
        suspendCancellableCoroutine { continuation ->
            launch(Dispatchers.IO) {
                val connection = url.openConnection() as HttpURLConnection
                continuation.invokeOnCancellation { connection.disconnect() }
                try {
                    if (!continuation.isActive) return@launch
                    checkSession()
                    connection.requestMethod = "POST"
                    connection.instanceFollowRedirects = false
                    connection.connectTimeout = 10_000
                    connection.readTimeout = 90_000
                    connection.doOutput = true
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("Content-Type", "application/json")
                    val bytes = body.toString().toByteArray(Charsets.UTF_8)
                    connection.setFixedLengthStreamingMode(bytes.size)
                    connection.outputStream.use { it.write(bytes) }
                    val status = connection.responseCode
                    if (status != 200) throw StudyDataException(when (status) {
                        400 -> ErrorCode.INVALID_INPUT
                        401 -> ErrorCode.UNAUTHENTICATED
                        403 -> ErrorCode.FORBIDDEN
                        404 -> ErrorCode.NOT_FOUND
                        else -> ErrorCode.UNAVAILABLE
                    })
                    val result = connection.inputStream.use { stream ->
                        val limit = 128_000
                        val response = ByteArray(limit + 1)
                        var offset = 0
                        while (offset < response.size) {
                            val count = stream.read(response, offset, response.size - offset)
                            if (count == -1) break
                            offset += count
                        }
                        if (offset > limit) throw StudyDataException(ErrorCode.UNAVAILABLE)
                        JSONObject(String(response, 0, offset, Charsets.UTF_8))
                    }
                    checkSession()
                    continuation.resume(result)
                } catch (canceled: CancellationException) {
                    throw canceled
                } catch (error: StudyDataException) {
                    continuation.resumeWithException(error)
                } catch (_: UnknownHostException) {
                    continuation.resumeWithException(StudyDataException(ErrorCode.OFFLINE))
                } catch (_: IOException) {
                    continuation.resumeWithException(StudyDataException(ErrorCode.UNAVAILABLE))
                } catch (_: JSONException) {
                    continuation.resumeWithException(StudyDataException(ErrorCode.UNAVAILABLE))
                } finally {
                    connection.disconnect()
                }
            }
        }
    }
}
