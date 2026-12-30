package com.example.dailylearn.feature.practice.data

import com.example.dailylearn.BuildConfig
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.practice.domain.Choice
import com.example.dailylearn.feature.practice.domain.Exam
import com.example.dailylearn.feature.practice.domain.ExamQuestion
import com.example.dailylearn.feature.practice.domain.ExamRequest
import com.example.dailylearn.feature.practice.domain.ExamRetry
import java.text.SimpleDateFormat
import java.util.Locale
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal fun ExamRequest.toJson(session: StudySession): JSONObject {
    if (!isValid(session)) throw StudyDataException(ErrorCode.INVALID_INPUT)
    return JSONObject().apply {
        put("requestId", requestId)
        put("workspaceId", session.workspaceId)
        put("questionCount", questionCount)
        put("language", language)
        if (document == null) {
            put("sourceType", "TOPIC")
            put("topic", topic.trim())
        } else {
            put("sourceType", "DOCUMENT")
            put("documentId", document.documentId)
            put("documentVersion", document.documentVersion)
        }
    }
}

private fun JSONObject.objects(key: String) = getJSONArray(key).let { array ->
    List(array.length()) { array.getJSONObject(it) }
}

internal fun ExamRequest.parse(response: JSONObject): Exam {
    require(response.get("schemaVersion") == 1 && response.get("requestId") == requestId)
    val questions = response.objects("questions").map { item ->
        if (item.has("topic")) require((item.get("topic") as String).isNotBlank())
        ExamQuestion(
            id = item.get("questionId") as String,
            prompt = item.get("prompt") as String,
            options = item.objects("options").map {
                Choice(it.get("optionId") as String, it.get("text") as String)
            },
            correctOptionId = item.get("correctOptionId") as String,
            explanation = item.get("explanation") as String,
            citations = item.objects("sources").map {
                Citation(
                    it.get("documentId") as String,
                    it.get("documentVersion") as Int,
                    it.get("pageNumber") as Int,
                    it.get("chunkId") as String,
                    it.get("excerpt") as String,
                )
            },
        )
    }
    val exam = Exam(
        response.get("quizId") as String,
        response.get("quizVersion") as Int,
        title,
        questions,
        ai = response.get("generatedByAi") as Boolean,
    )
    require(accepts(exam))
    return exam
}

internal class ExamGeneration(
    private val baseUrl: String?,
    private val token: suspend () -> String,
) {
    val available get() = !baseUrl.isNullOrBlank()

    suspend fun generate(session: StudySession, request: ExamRequest): Exam = withContext(Dispatchers.IO) {
        if (!available) throw StudyDataException(ErrorCode.UNAVAILABLE)
        try {
            val url = URL(requireNotNull(baseUrl).trimEnd('/') + "/v1/quizzes")
            require(url.host.isNotBlank() && url.userInfo == null && url.query == null && url.ref == null)
            require(url.protocol == "https" ||
                (BuildConfig.DEBUG && url.protocol == "http" && url.host in setOf("127.0.0.1", "10.0.2.2")))
            val body = request.toJson(session).toString().toByteArray()
            if (body.size > 32_768) throw StudyDataException(ErrorCode.INVALID_INPUT)
            val bearer = token()
            if (bearer.isBlank() || bearer.any(Char::isWhitespace)) throw StudyDataException(ErrorCode.UNAUTHENTICATED)
            ensureActive()
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "POST"
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 10_000
                connection.readTimeout = 90_000
                connection.doOutput = true
                connection.setRequestProperty("Authorization", "Bearer $bearer")
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
                val status = connection.responseCode
                if (status == 429 || status == 503) {
                    val wait = retryDelayMillis(connection.getHeaderField("Retry-After"), System.currentTimeMillis())
                    if (wait > 0) throw ExamRetry(status, wait)
                }
                if (status != 200) throw StudyDataException(examError(status))
                val raw = connection.inputStream.bufferedReader().use { reader ->
                    val buffer = CharArray(8192)
                    buildString {
                        while (true) {
                            ensureActive()
                            val count = reader.read(buffer)
                            if (count < 0) break
                            require(length + count <= 2_000_000)
                            append(buffer, 0, count)
                        }
                    }
                }
                request.parse(JSONObject(raw))
            } finally {
                connection.disconnect()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (retry: ExamRetry) {
            throw retry
        } catch (error: StudyDataException) {
            throw error
        } catch (_: UnknownHostException) {
            throw StudyDataException(ErrorCode.OFFLINE)
        } catch (_: ConnectException) {
            throw StudyDataException(ErrorCode.OFFLINE)
        } catch (_: Exception) {
            throw StudyDataException(ErrorCode.UNAVAILABLE)
        }
    }
}

internal fun examError(status: Int) = when (status) {
    400 -> ErrorCode.INVALID_INPUT
    401 -> ErrorCode.UNAUTHENTICATED
    403 -> ErrorCode.FORBIDDEN
    404 -> ErrorCode.NOT_FOUND
    409 -> ErrorCode.CONFLICT
    429 -> ErrorCode.QUOTA_EXCEEDED
    else -> ErrorCode.UNAVAILABLE
}

internal fun retryDelayMillis(header: String?, now: Long): Long {
    val value = header?.trim() ?: return 0
    value.toLongOrNull()?.let { return it.coerceIn(0, Long.MAX_VALUE / 1000) * 1000 }
    val format = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply { isLenient = false }
    val date = format.parse(value, java.text.ParsePosition(0)) ?: return 0
    return (date.time - now).coerceAtLeast(0)
}
