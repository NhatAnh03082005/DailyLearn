package com.example.dailylearn.feature.practice.data

import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.feature.practice.domain.Choice
import com.example.dailylearn.feature.practice.domain.Exam
import com.example.dailylearn.feature.practice.domain.ExamQuestion
import org.json.JSONArray
import org.json.JSONObject

/** Internal snapshot format shared by saved exams and attempts. */
internal object ExamJson {
    fun encode(exam: Exam): String = JSONObject()
        .put("schemaVersion", 1).put("id", exam.id).put("version", exam.version)
        .put("title", exam.title).put("ai", exam.ai).put("deckId", exam.deckId)
        .put("questions", JSONArray(exam.questions.map { question ->
            JSONObject().put("id", question.id).put("prompt", question.prompt)
                .put("correctOptionId", question.correctOptionId)
                .put("explanation", question.explanation).put("cardId", question.cardId)
                .put("options", JSONArray(question.options.map {
                    JSONObject().put("id", it.id).put("text", it.text)
                }))
                .put("citations", JSONArray(question.citations.map {
                    JSONObject().put("documentId", it.documentId).put("documentVersion", it.documentVersion)
                        .put("pageNumber", it.pageNumber).put("chunkId", it.chunkId).put("excerpt", it.excerpt)
                }))
        })).toString()

    fun decode(raw: String): Exam = with(JSONObject(raw)) {
        require(getInt("schemaVersion") == 1)
        Exam(
            getString("id"), getInt("version"), getString("title"),
            questions = objects("questions") {
                ExamQuestion(
                    getString("id"), getString("prompt"),
                    options = objects("options") { Choice(getString("id"), getString("text")) },
                    correctOptionId = getString("correctOptionId"),
                    explanation = getString("explanation"),
                    citations = objects("citations") {
                        Citation(getString("documentId"), getInt("documentVersion"), getInt("pageNumber"),
                            getString("chunkId"), getString("excerpt"))
                    },
                    cardId = opt("cardId") as? String,
                )
            },
            ai = getBoolean("ai"),
            deckId = opt("deckId") as? String,
        )
    }

    private fun <T> JSONObject.objects(name: String, read: JSONObject.() -> T): List<T> {
        val array = getJSONArray(name)
        return List(array.length()) { array.getJSONObject(it).read() }
    }
}
