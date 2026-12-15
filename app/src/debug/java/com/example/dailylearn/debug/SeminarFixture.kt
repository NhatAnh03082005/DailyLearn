package com.example.dailylearn.debug

import android.content.res.AssetManager
import com.example.dailylearn.core.data.Solution
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DeviceSession
import com.example.dailylearn.core.model.DeviceSessionStatus
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.QuotaSnapshot
import com.example.dailylearn.core.model.ReviewCard
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.UploadStatus
import org.json.JSONArray
import org.json.JSONObject

internal class SeminarFixture(
    val session: StudySession,
    val document: DocumentMetadata,
    val searchQuery: String,
    val searchAliases: List<String>,
    val searchResult: Citation,
    val flashcards: List<ReviewCard>,
    val solveQuestion: String,
    val solution: Solution,
    val ocrAsset: String,
    val ocrText: String,
    val chatMessage: String,
    val conversationId: String,
    val chatDeltas: List<String>,
    val chatCitations: List<Citation>,
    val quota: QuotaSnapshot,
    val learningEvent: LearningEvent,
    val deviceSession: DeviceSession,
) {
    val pdfAsset: String get() = "seminar/${document.fileName}"

    /**
     * Copy of the sample data for a signed-in account (F01/F03). The sample document joins the active workspace
     * so the other features keep working, while their stored data is scoped by the real user and workspace.
     */
    fun rebasedOn(active: StudySession) = SeminarFixture(
        session = active,
        document = document.copy(workspaceId = active.workspaceId),
        searchQuery, searchAliases, searchResult, flashcards, solveQuestion, solution, ocrAsset, ocrText,
        chatMessage, conversationId, chatDeltas, chatCitations,
    )

    companion object {
        fun load(assets: AssetManager): SeminarFixture {
            val root = JSONObject(
                assets.open("seminar/day-one.json").bufferedReader().use { it.readText() }
            )
            val session = root.getJSONObject("session")
            val document = root.getJSONObject("document")
            val search = root.getJSONObject("search")
            val solve = root.getJSONObject("solve")
            val ocr = root.getJSONObject("ocr")
            val chat = root.getJSONObject("chat")
            val quota = root.getJSONObject("quota")
            val learningEvent = root.getJSONObject("learningEvent")
            val deviceSession = root.getJSONObject("deviceSession")
            return SeminarFixture(
                session = StudySession(
                    userId = session.getString("userId"),
                    displayName = session.getString("displayName"),
                    workspaceId = session.getString("workspaceId"),
                    workspaceName = session.getString("workspaceName"),
                ),
                document = document.documentMetadata(),
                searchQuery = search.getString("query"),
                searchAliases = search.getJSONArray("aliases").strings(),
                searchResult = search.getJSONObject("result").citation(),
                flashcards = root.getJSONArray("flashcards").objects { card ->
                    ReviewCard(
                        cardId = card.getString("cardId"),
                        question = card.getString("question"),
                        answer = card.getString("answer"),
                        citation = card.getJSONObject("citation").citation(),
                    )
                },
                solveQuestion = solve.getString("question"),
                solution = Solution(
                    steps = solve.getJSONArray("steps").strings(),
                    answer = solve.getString("answer"),
                    citations = solve.getJSONArray("citations").objects { it.citation() },
                ),
                ocrAsset = "seminar/${ocr.getString("assetFile")}",
                ocrText = ocr.getString("text"),
                chatMessage = chat.getString("message"),
                conversationId = chat.getString("conversationId"),
                chatDeltas = chat.getJSONArray("deltas").strings(),
                chatCitations = chat.getJSONArray("citations").objects { it.citation() },
                quota = QuotaSnapshot(
                    workspaceId = quota.getString("workspaceId"),
                    aiRequestsRemaining = quota.getInt("aiRequestsRemaining"),
                    storageBytesUsed = quota.getLong("storageBytesUsed"),
                ),
                learningEvent = LearningEvent(
                    eventId = learningEvent.getString("eventId"),
                    workspaceId = learningEvent.getString("workspaceId"),
                    featureId = learningEvent.getString("featureId"),
                    occurredAt = learningEvent.getString("occurredAt"),
                    topic = learningEvent.getString("topic"),
                ),
                deviceSession = DeviceSession(
                    deviceId = deviceSession.getString("deviceId"),
                    deviceName = deviceSession.getString("deviceName"),
                    status = DeviceSessionStatus.valueOf(deviceSession.getString("status")),
                ),
            )
        }
    }
}

internal fun JSONObject.citation() = Citation(
    documentId = getString("documentId"),
    documentVersion = getInt("documentVersion"),
    pageNumber = getInt("pageNumber"),
    chunkId = getString("chunkId"),
    excerpt = getString("excerpt"),
)

internal fun JSONObject.documentMetadata() = DocumentMetadata(
    documentId = getString("documentId"),
    workspaceId = getString("workspaceId"),
    documentVersion = getInt("documentVersion"),
    fileName = getString("fileName"),
    mimeType = getString("mimeType"),
    storagePath = getString("storagePath"),
    pageCount = getInt("pageCount"),
    uploadStatus = UploadStatus.valueOf(getString("uploadStatus")),
    indexStatus = IndexStatus.valueOf(getString("indexStatus")),
)

private fun JSONArray.strings() = List(length()) { getString(it) }

private fun <T> JSONArray.objects(parse: (JSONObject) -> T) = List(length()) {
    parse(getJSONObject(it))
}
