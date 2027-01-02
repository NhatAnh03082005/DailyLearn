package com.example.dailylearn.feature.community.data

import android.net.Uri
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.domain.CommunityBoard
import com.example.dailylearn.feature.community.domain.CommunityComment
import com.example.dailylearn.feature.community.domain.CommunityDeck
import com.example.dailylearn.feature.community.domain.CommunityDeckContent
import com.example.dailylearn.feature.community.domain.CommunityDeckSummary
import com.example.dailylearn.feature.community.domain.CommunityFeedItem
import com.example.dailylearn.feature.community.domain.CommunityPage
import com.example.dailylearn.feature.community.domain.CommunityPost
import com.example.dailylearn.feature.community.domain.CommunityPostContent
import com.example.dailylearn.feature.community.domain.CommunityTerms
import com.example.dailylearn.feature.community.domain.ContentType
import com.example.dailylearn.feature.community.domain.ModerationItem
import com.example.dailylearn.feature.community.domain.ModerationStatus
import com.example.dailylearn.feature.community.domain.PublicCard
import com.example.dailylearn.feature.community.domain.ReportResult
import com.example.dailylearn.feature.community.domain.ReportTarget
import com.example.dailylearn.feature.community.domain.UnavailableSavedPost
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal class HttpCommunityBoard(
    endpoint: String,
    allowLocalEmulator: Boolean,
    private val session: StudySession,
    private val token: suspend () -> String,
) : CommunityBoard {
    private val base = runCatching { URI(endpoint.trimEnd('/')) }.getOrNull()?.takeIf {
        !it.host.isNullOrBlank() && it.userInfo == null && it.query == null && it.fragment == null &&
            (it.scheme == "https" || (allowLocalEmulator && it.scheme == "http" &&
                it.host in setOf("127.0.0.1", "10.0.2.2")))
    }

    override suspend fun listPosts(session: StudySession) = posts(session).items

    override suspend fun posts(session: StudySession, before: String?): CommunityPage<CommunityPost> {
        requireSession(session)
        return read { call("posts" + cursor(before)).page { it.post() } }
    }

    override suspend fun publish(session: StudySession, requestId: String, content: CommunityPostContent): CommunityPost {
        requireSession(session)
        val scopedId = "${session.workspaceId}\u0000$requestId"
        val receipt = UUID.nameUUIDFromBytes(scopedId.toByteArray(Charsets.UTF_8)).toString()
        return read {
            call("posts", JSONObject().put("requestId", receipt).put("type", content.type.name)
                .put("body", content.body).put("title", content.title).put("subject", content.subject)).post()
        }
    }

    override suspend fun post(id: String) = read { call("posts/${Uri.encode(id)}").post() }

    override suspend fun toggleLike(postId: String, enabled: Boolean): Pair<Boolean, Int> = read {
        val data = call("posts/" + Uri.encode(postId) + "/like", JSONObject().put("liked", enabled))
        data.getBoolean("liked") to data.getInt("likeCount")
    }

    override suspend fun toggleSave(postId: String, enabled: Boolean): Boolean = read {
        call("posts/" + Uri.encode(postId) + "/save", JSONObject().put("saved", enabled)).getBoolean("saved")
    }

    override suspend fun editPost(postId: String, content: CommunityPostContent): CommunityPost = read {
        call(
            "posts/" + Uri.encode(postId),
            JSONObject().put("type", content.type.name).put("body", content.body)
                .put("title", content.title).put("subject", content.subject),
            httpMethod = "PUT",
        ).post()
    }

    override suspend fun deletePost(postId: String) {
        call("posts/" + Uri.encode(postId), httpMethod = "DELETE")
    }

    override suspend fun setResolved(postId: String, resolved: Boolean): Boolean = read {
        call("posts/" + Uri.encode(postId) + "/resolved", JSONObject().put("resolved", resolved))
            .getBoolean("resolved")
    }

    override suspend fun ownedPosts(before: String?) = read {
        call("posts/mine" + cursor(before)).page { it.post() }
    }

    override suspend fun savedPosts(before: String?): CommunityPage<CommunityFeedItem> = read {
        val nextPage = before?.let { "&before=" + Uri.encode(it) }.orEmpty()
        call("posts/saved?includeUnavailable=true" + nextPage).page { item ->
            if (item.optBoolean("unavailable")) UnavailableSavedPost(item.getString("id")) else item.post()
        }
    }

    override suspend fun comments(postId: String, before: String?) = read {
        call("posts/${Uri.encode(postId)}/comments" + cursor(before)).page {
            CommunityComment(it.getString("id"), it.getString("authorId"), it.getString("body"))
        }
    }

    override suspend fun comment(postId: String, requestId: String, body: String) {
        call("posts/${Uri.encode(postId)}/comments", JSONObject().put("requestId", requestId).put("body", body))
    }

    override suspend fun decks(before: String?) = read {
        call("decks" + cursor(before)).page {
            CommunityDeckSummary(it.getString("sharedDeckId"), it.getString("title"), it.getString("topic"),
                it.getInt("cardCount"))
        }
    }

    override suspend fun deck(id: String) = read {
        val response = call("decks/${Uri.encode(id)}")
        if (response.getInt("schemaVersion") != 1) invalidResponse()
        val cards = response.getJSONArray("cards").mapItems {
            PublicCard(it.getString("question"), it.getString("answer"))
        }
        CommunityDeck(response.getString("sharedDeckId"), response.getInt("snapshotVersion"),
            CommunityDeckContent(response.getString("title"), response.getString("topic"), cards))
    }

    override suspend fun publishDeck(requestId: String, content: CommunityDeckContent) {
        val cards = JSONArray(content.cards.map { JSONObject().put("question", it.question).put("answer", it.answer) })
        call("decks", JSONObject().put("requestId", requestId).put("title", content.title)
            .put("topic", content.topic).put("cards", cards))
    }

    override suspend fun terms() = read {
        val data = call("terms")
        val version = data.getInt("currentVersion")
        CommunityTerms(version, data.optInt("acceptedVersion", -1) == version)
    }

    override suspend fun acceptTerms(version: Int) {
        call("terms", JSONObject().put("version", version))
    }

    override suspend fun blockedUsers() = read {
        val ids = call("blocks").getJSONArray("items")
        List(ids.length(), ids::getString)
    }

    override suspend fun setBlocked(userId: String, blocked: Boolean) {
        call("blocks", JSONObject().put("userId", userId).put("blocked", blocked))
    }

    override suspend fun report(target: ReportTarget) = read {
        val data = call("reports", target.json())
        ReportResult(data.getString("reportId"), data.getBoolean("alreadyReported"), data.status())
    }

    override suspend fun status(target: ReportTarget) = read { call("status", target.json()).status() }

    override suspend fun canModerate() = read { call("session").getBoolean("canModerate") }

    override suspend fun reviewQueue() = read {
        call("moderation").getJSONArray("items").mapItems {
            val target = ReportTarget(ContentType.valueOf(it.getString("contentType")), it.getString("contentId"),
                it.optional("conversationId"))
            ModerationItem(target, it.optional("body"))
        }
    }

    override suspend fun resolve(target: ReportTarget, status: ModerationStatus) {
        call("moderation", target.json().put("moderationStatus", status.name))
    }

    private fun requireSession(requested: StudySession) {
        if (session.userId != requested.userId || session.workspaceId != requested.workspaceId) {
            throw StudyDataException(ErrorCode.FORBIDDEN)
        }
    }

    private suspend fun call(path: String, body: JSONObject? = null, httpMethod: String? = null): JSONObject {
        val root = base ?: throw StudyDataException(ErrorCode.UNAVAILABLE)
        val accessToken = token().takeIf(String::isNotBlank) ?: throw StudyDataException(ErrorCode.UNAUTHENTICATED)
        return withContext(Dispatchers.IO) {
            try {
                val connection = URI("$root/v1/community/$path").toURL().openConnection() as HttpURLConnection
                try {
                    connection.instanceFollowRedirects = false
                    connection.connectTimeout = 7_000
                    connection.readTimeout = 12_000
                    connection.setRequestProperty("Authorization", "Bearer $accessToken")
                    connection.setRequestProperty("Accept", "application/json")
                    val method = httpMethod ?: if (body != null) "POST" else "GET"
                    connection.requestMethod = method
                    if (body != null) {
                        val bytes = body.toString().toByteArray(Charsets.UTF_8)
                        if (bytes.size > 2 * 1024 * 1024) throw StudyDataException(ErrorCode.INVALID_INPUT)
                        connection.doOutput = true
                        connection.setRequestProperty("Content-Type", "application/json")
                        connection.setFixedLengthStreamingMode(bytes.size)
                        connection.outputStream.use { it.write(bytes) }
                    }
                    val status = connection.responseCode
                    if (status !in 200..299) throw StudyDataException(
                        when (status) {
                            400, 413, 422 -> ErrorCode.INVALID_INPUT
                            401 -> ErrorCode.UNAUTHENTICATED
                            403 -> ErrorCode.FORBIDDEN
                            404 -> ErrorCode.NOT_FOUND
                            409 -> ErrorCode.CONFLICT
                            429 -> ErrorCode.QUOTA_EXCEEDED
                            else -> ErrorCode.UNAVAILABLE
                        },
                    )
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(8192)
                        val output = ByteArrayOutputStream()
                        var count = input.read(buffer)
                        while (count != -1) {
                            if (output.size() + count > 4 * 1024 * 1024) invalidResponse()
                            output.write(buffer, 0, count)
                            count = input.read(buffer)
                        }
                        JSONObject(output.toString(Charsets.UTF_8.name()))
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (_: IOException) {
                throw StudyDataException(ErrorCode.OFFLINE)
            } catch (_: JSONException) {
                invalidResponse()
            }
        }
    }

    private suspend fun <T> read(block: suspend () -> T): T = try {
        block()
    } catch (_: JSONException) {
        invalidResponse()
    } catch (_: IllegalArgumentException) {
        invalidResponse()
    }

    private fun JSONObject.status() =
        ModerationStatus.entries.firstOrNull { it.name == getString("moderationStatus") } ?: ModerationStatus.REMOVED

    private fun JSONObject.post() = CommunityPost(
        authorId = getString("authorId"), requestId = getString("id"),
        content = CommunityPostContent(CommunityDraft.PostType.valueOf(getString("type")), getString("body"),
            optional("title"), optional("subject")),
        publishedAtMillis = getLong("publishedAtMillis"), id = getString("id"),
        likeCount = optInt("likeCount", 0), likedByViewer = optBoolean("likedByViewer", false),
        savedByViewer = optBoolean("savedByViewer", false), resolved = optBoolean("resolved", false),
    )

    private fun JSONObject.optional(key: String) = if (isNull(key)) null else getString(key)

    private fun <T> JSONObject.page(transform: (JSONObject) -> T) =
        CommunityPage(getJSONArray("items").mapItems(transform), optional("nextCursor"))

    private fun <T> JSONArray.mapItems(transform: (JSONObject) -> T) =
        List(length()) { transform(getJSONObject(it)) }

    private fun ReportTarget.json() = JSONObject().put("contentType", type.name).put("contentId", id)
        .put("conversationId", conversationId)

    private fun cursor(value: String?) = value?.let { "?before=${Uri.encode(it)}" }.orEmpty()

    private fun invalidResponse(): Nothing = throw StudyDataException(ErrorCode.UNAVAILABLE)
}
