package com.example.dailylearn.feature.assessment

import com.example.dailylearn.core.model.Citation
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal class QuestionVersionConflict : Exception()

internal interface QuestionBankRepository {
    suspend fun questions(): List<Question>
    suspend fun save(draft: QuestionDraft, editing: Question? = null): Question
}

internal class LocalQuestionBankRepository(private val storage: AssessmentStorage) : QuestionBankRepository {
    override suspend fun questions(): List<Question> = storage.read("questions") { rows ->
        List(rows.length()) { rows.getJSONObject(it).toQuestion() }
    }

    override suspend fun save(draft: QuestionDraft, editing: Question?): Question {
        val normalized = draft.normalized()
        require(normalized.isValid())
        return storage.update("questions") { rows ->
            if (editing == null) {
                Question(UUID.randomUUID().toString(), 1, normalized).also { rows.put(it.toJson()) }
            } else {
                val index = (0 until rows.length()).firstOrNull { rows.getJSONObject(it).getString("id") == editing.id }
                    ?: throw QuestionVersionConflict()
                val current = rows.getJSONObject(index).toQuestion()
                if (current.version != editing.version) throw QuestionVersionConflict()
                current.copy(version = current.version + 1, draft = normalized).also { rows.put(index, it.toJson()) }
            }
        }
    }
}

internal fun Question.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("version", version)
    .put("text", draft.text)
    .put("topic", draft.topic)
    .put("options", JSONArray(draft.options))
    .put("correctOption", checkNotNull(draft.correctOption))
    .apply {
        draft.source?.let {
            put("source", JSONObject().put("documentId", it.documentId).put("documentVersion", it.documentVersion)
                .put("pageNumber", it.pageNumber).put("chunkId", it.chunkId).put("excerpt", it.excerpt))
        }
    }

internal fun JSONObject.toQuestion(): Question {
    val options = getJSONArray("options")
    val source = optJSONObject("source")?.let {
        Citation(it.getString("documentId"), it.getInt("documentVersion"), it.getInt("pageNumber"),
            it.getString("chunkId"), it.getString("excerpt"))
    }
    val draft = QuestionDraft(getString("text"), getString("topic"), List(options.length()) { options.getString(it) },
        getInt("correctOption"), source)
    check(draft.isValid())
    return Question(getString("id"), getInt("version"), draft)
}
