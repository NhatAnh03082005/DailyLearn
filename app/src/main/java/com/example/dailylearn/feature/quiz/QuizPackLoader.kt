package com.example.dailylearn.feature.quiz

import com.example.dailylearn.core.model.Citation
import org.json.JSONArray
import org.json.JSONObject

/** Parses and validates versioned approved quiz packs using Android's built-in org.json. */
internal object QuizPackLoader {
    fun parse(rawJson: String): ApprovedQuizPack {
        val root = JSONObject(rawJson)
        val packId = root.getString("packId").trim()
        val version = root.getInt("packVersion")
        val title = root.getString("title").trim()
        val subject = root.getString("subject").trim()
        val sourceTitle = root.getString("sourceTitle").trim()
        val sourceUrl = root.getString("sourceUrl").trim()
        val license = root.getString("license").trim()
        require(packId.isNotEmpty() && version >= 1 && title.isNotEmpty() && subject.isNotEmpty())
        require(sourceTitle.isNotEmpty() && license.isNotEmpty())

        val questions = decodeQuestions(root.getJSONArray("questions"))
        require(questions.isNotEmpty()) { "Quiz pack has no questions." }
        return ApprovedQuizPack(
            packId = packId,
            version = version,
            title = title,
            subject = subject,
            sourceTitle = sourceTitle,
            sourceUrl = sourceUrl,
            license = license,
            questions = questions,
        )
    }

    fun encodeQuestions(questions: List<ApprovedQuestion>): String = JSONArray().apply {
        questions.forEach { put(encodeQuestion(it)) }
    }.toString()

    fun encodeQuestion(question: ApprovedQuestion): JSONObject = JSONObject()
        .put("questionId", question.questionId)
        .put("topic", question.topic)
        .put("prompt", question.prompt)
        .put("options", JSONArray().apply {
            question.options.forEach { opt ->
                put(JSONObject().put("id", opt.id).put("text", opt.text))
            }
        })
        .put("correctOptionId", question.correctOptionId)
        .put("explanation", question.explanation)
        .apply {
            question.citation?.let { cit ->
                put(
                    "citation",
                    JSONObject()
                        .put("documentId", cit.documentId)
                        .put("documentVersion", cit.documentVersion)
                        .put("pageNumber", cit.pageNumber)
                        .put("chunkId", cit.chunkId)
                        .put("excerpt", cit.excerpt),
                )
            }
        }

    fun decodeQuestions(rawJson: String): List<ApprovedQuestion> = decodeQuestions(JSONArray(rawJson))

    fun decodeQuestion(rawJson: String): ApprovedQuestion = decodeQuestion(JSONObject(rawJson))

    private fun decodeQuestions(array: JSONArray): List<ApprovedQuestion> {
        val seenIds = hashSetOf<String>()
        return List(array.length()) { index ->
            val question = decodeQuestion(array.getJSONObject(index))
            require(seenIds.add(question.questionId)) { "Duplicate questionId: ${question.questionId}" }
            question
        }
    }

    private fun decodeQuestion(obj: JSONObject): ApprovedQuestion {
        val id = obj.getString("questionId").trim()
        val topic = obj.getString("topic").trim()
        val prompt = obj.getString("prompt").trim()
        val explanation = obj.getString("explanation").trim()
        val correctOptionId = obj.getString("correctOptionId").trim()
        require(id.isNotEmpty() && topic.isNotEmpty() && prompt.isNotEmpty() && explanation.isNotEmpty())

        val optionsArray = obj.getJSONArray("options")
        require(optionsArray.length() >= 2) { "Question $id needs at least 2 options." }
        val seenOptionIds = hashSetOf<String>()
        val options = List(optionsArray.length()) { idx ->
            val opt = optionsArray.getJSONObject(idx)
            val optId = opt.getString("id").trim()
            val optText = opt.getString("text").trim()
            require(optId.isNotEmpty() && optText.isNotEmpty())
            require(seenOptionIds.add(optId)) { "Duplicate option id $optId in $id" }
            QuizOption(optId, optText)
        }
        require(correctOptionId in seenOptionIds) { "Invalid correctOptionId $correctOptionId in $id" }

        val citation = if (obj.has("citation") && !obj.isNull("citation")) {
            val c = obj.getJSONObject("citation")
            Citation(
                documentId = c.getString("documentId"),
                documentVersion = c.getInt("documentVersion"),
                pageNumber = c.getInt("pageNumber"),
                chunkId = c.getString("chunkId"),
                excerpt = c.getString("excerpt"),
            )
        } else {
            null
        }
        return ApprovedQuestion(id, topic, prompt, options, correctOptionId, explanation, citation)
    }

    fun encodeAnswers(answers: List<QuizAnswerRecord>): String = JSONArray().apply {
        answers.forEach { rec ->
            put(
                JSONObject()
                    .put("questionId", rec.questionId)
                    .put("displayedOptionIds", JSONArray(rec.displayedOptionIds))
                    .put("selectedOptionId", rec.selectedOptionId ?: JSONObject.NULL)
                    .put("correctOptionId", rec.correctOptionId)
                    .put("isCorrect", rec.isCorrect)
            )
        }
    }.toString()

    fun decodeAnswers(rawJson: String): List<QuizAnswerRecord> {
        val array = JSONArray(rawJson)
        return List(array.length()) { idx ->
            val obj = array.getJSONObject(idx)
            val displayed = obj.getJSONArray("displayedOptionIds")
            QuizAnswerRecord(
                questionId = obj.getString("questionId"),
                displayedOptionIds = List(displayed.length()) { displayed.getString(it) },
                selectedOptionId = if (obj.isNull("selectedOptionId")) null else obj.getString("selectedOptionId"),
                correctOptionId = obj.getString("correctOptionId"),
                isCorrect = obj.getBoolean("isCorrect"),
            )
        }
    }
}
