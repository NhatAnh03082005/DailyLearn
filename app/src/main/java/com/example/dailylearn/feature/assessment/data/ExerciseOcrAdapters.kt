package com.example.dailylearn.feature.assessment.data

import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.feature.assessment.domain.ExerciseOcr
import com.example.dailylearn.feature.assessment.domain.ExerciseOcrBlock
import com.example.dailylearn.feature.assessment.domain.ExerciseOcrImage
import com.example.dailylearn.feature.assessment.domain.ExerciseOcrResult
import com.example.dailylearn.feature.assessment.domain.OcrContent
import java.io.File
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

internal class LocalExerciseOcr(private val recognizeText: suspend (File) -> String) : ExerciseOcr {
    override suspend fun recognize(image: ExerciseOcrImage, content: OcrContent): ExerciseOcrResult {
        val text = recognizeText(image.file)
        return ExerciseOcrResult(text, text.lineSequence().filter(String::isNotBlank)
            .map { ExerciseOcrBlock("text", it) }.toList())
    }
}

internal class HttpExerciseOcr(
    baseUrl: String,
    allowEmulatorHttp: Boolean,
    private val language: String,
    private val token: suspend () -> String?,
    private val checkSession: () -> Unit,
) : ExerciseOcr {
    private val endpoint = URL(baseUrl.trimEnd('/') + "/v1/ocr/advanced").also {
        require(it.userInfo == null && it.query == null && it.ref == null && it.host.isNotBlank())
        require(it.protocol == "https" ||
            (allowEmulatorHttp && it.protocol == "http" && it.host in setOf("10.0.2.2", "127.0.0.1")))
    }

    override suspend fun recognize(image: ExerciseOcrImage, content: OcrContent): ExerciseOcrResult {
        val idToken = token()?.takeIf { it.isNotBlank() && it.length <= 8192 && it.none(Char::isWhitespace) }
            ?: throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        if (image.mimeType !in setOf("image/png", "image/jpeg") || image.file.length() !in 1L..(8L * 1024 * 1024)) {
            throw StudyDataException(ErrorCode.INVALID_INPUT)
        }
        return send(image, content, idToken).also { checkSession() }
    }

    private suspend fun send(image: ExerciseOcrImage, content: OcrContent, idToken: String): ExerciseOcrResult =
        coroutineScope {
            suspendCancellableCoroutine { result ->
                launch(Dispatchers.IO) {
                    val connection = URL("$endpoint?pipeline=${content.wireValue}&language=$language")
                        .openConnection() as HttpURLConnection
                    result.invokeOnCancellation { connection.disconnect() }
                    try {
                        if (!result.isActive) return@launch
                        connection.requestMethod = "POST"
                        connection.instanceFollowRedirects = false
                        connection.connectTimeout = 10_000
                        connection.readTimeout = 135_000
                        connection.doOutput = true
                        connection.setRequestProperty("Authorization", "Bearer $idToken")
                        connection.setRequestProperty("Content-Type", image.mimeType)
                        connection.setRequestProperty("Accept", "text/event-stream")
                        connection.setFixedLengthStreamingMode(image.file.length())
                        connection.outputStream.use { output -> image.file.inputStream().use { it.copyTo(output) } }
                        val status = connection.responseCode
                        if (status != 200) throw StudyDataException(httpError(status))
                        if (connection.contentType?.startsWith("text/event-stream") != true) {
                            throw StudyDataException(ErrorCode.UNAVAILABLE)
                        }
                        val output = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                            var event = ""
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.length > 1_000_000) throw StudyDataException(ErrorCode.UNAVAILABLE)
                                if (line.startsWith("event: ")) event = line.substringAfter(": ")
                                if (line.startsWith("data: ")) {
                                    val data = JSONObject(line.substringAfter(": "))
                                    if (event == "result") return@use parseResult(data)
                                    if (event == "error") {
                                        val code = ErrorCode.entries.firstOrNull { it.name == data.optString("code") }
                                        throw StudyDataException(code ?: ErrorCode.UNAVAILABLE)
                                    }
                                }
                            }
                            throw StudyDataException(ErrorCode.UNAVAILABLE)
                        }
                        result.resume(output)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: StudyDataException) {
                        result.resumeWithException(failure)
                    } catch (_: UnknownHostException) {
                        result.resumeWithException(StudyDataException(ErrorCode.OFFLINE))
                    } catch (_: IOException) {
                        result.resumeWithException(StudyDataException(ErrorCode.UNAVAILABLE))
                    } catch (_: JSONException) {
                        result.resumeWithException(StudyDataException(ErrorCode.UNAVAILABLE))
                    } finally {
                        connection.disconnect()
                    }
                }
            }
        }

    private fun parseResult(data: JSONObject): ExerciseOcrResult {
        val blocks = data.getJSONArray("blocks")
        return ExerciseOcrResult(data.getString("text"), List(blocks.length()) { index ->
            val block = blocks.getJSONObject(index)
            ExerciseOcrBlock(block.getString("kind"), block.getString("content"))
        })
    }

    private fun httpError(status: Int): ErrorCode = when (status) {
        400 -> ErrorCode.INVALID_INPUT
        401 -> ErrorCode.UNAUTHENTICATED
        403 -> ErrorCode.FORBIDDEN
        else -> ErrorCode.UNAVAILABLE
    }
}
