package com.example.dailylearn.feature.assessment

import com.example.dailylearn.core.model.Citation
import java.util.Locale

internal const val QUESTION_OPTION_COUNT = 4

internal data class QuestionDraft(
    val text: String = "",
    val topic: String = "",
    val options: List<String> = List(QUESTION_OPTION_COUNT) { "" },
    val correctOption: Int? = null,
    val source: Citation? = null,
) {
    fun normalized(): QuestionDraft = copy(
        text = text.trim(), topic = topic.trim(), options = options.map(String::trim),
    )

    fun isValid(): Boolean {
        val draft = normalized()
        return draft.text.length in 1..500 &&
            draft.topic.length in 1..100 &&
            draft.options.size == QUESTION_OPTION_COUNT &&
            draft.options.all { it.length in 1..200 } &&
            draft.options.distinctBy { it.lowercase(Locale.ROOT) }.size == QUESTION_OPTION_COUNT &&
            draft.correctOption in draft.options.indices
    }
}

internal data class Question(val id: String, val version: Int, val draft: QuestionDraft)
