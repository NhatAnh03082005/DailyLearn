package com.example.dailylearn.feature.assessment

import org.json.JSONArray
import org.json.JSONObject

internal interface QuizRepository {
    suspend fun attempts(): List<QuizAttempt>
    suspend fun submit(draft: QuizDraft): QuizAttempt
    suspend fun markEventDelivered(attemptId: String): QuizAttempt
}

internal class LocalQuizRepository(
    private val storage: AssessmentStorage,
    private val clock: () -> Long = System::currentTimeMillis,
) : QuizRepository {
    override suspend fun attempts(): List<QuizAttempt> = storage.read("attempts") { rows ->
        List(rows.length()) { rows.getJSONObject(it).toAttempt() }.sortedByDescending(QuizAttempt::submittedAtMillis)
    }

    override suspend fun submit(draft: QuizDraft): QuizAttempt {
        require(draft.id.isNotBlank())
        gradeQuiz(draft)
        return storage.update("attempts") { rows ->
            val existing = rows.indexOf(draft.id)
            if (existing != null) rows.getJSONObject(existing).toAttempt()
            else QuizAttempt(draft, clock()).also { rows.put(it.toJson()) }
        }
    }

    override suspend fun markEventDelivered(attemptId: String): QuizAttempt = storage.update("attempts") { rows ->
        val index = rows.indexOf(attemptId) ?: error("Unknown quiz attempt")
        rows.getJSONObject(index).toAttempt().copy(eventDelivered = true).also { rows.put(index, it.toJson()) }
    }

    private fun JSONArray.indexOf(id: String): Int? =
        (0 until length()).firstOrNull { getJSONObject(it).getString("id") == id }

    private fun QuizAttempt.toJson(): JSONObject = JSONObject()
        .put("id", draft.id)
        .put("questions", JSONArray(draft.questions.map { it.toJson() }))
        .put("answers", JSONArray(draft.answers.map { it ?: JSONObject.NULL }))
        .put("sample", draft.sample)
        .put("submittedAtMillis", submittedAtMillis)
        .put("eventDelivered", eventDelivered)

    private fun JSONObject.toAttempt(): QuizAttempt {
        val questions = getJSONArray("questions")
        val answers = getJSONArray("answers")
        val draft = QuizDraft(
            id = getString("id"),
            questions = List(questions.length()) { questions.getJSONObject(it).toQuestion() },
            answers = List(answers.length()) { if (answers.isNull(it)) null else answers.getInt(it) },
            sample = getBoolean("sample"),
        )
        gradeQuiz(draft)
        return QuizAttempt(draft, getLong("submittedAtMillis"), getBoolean("eventDelivered"))
    }
}
