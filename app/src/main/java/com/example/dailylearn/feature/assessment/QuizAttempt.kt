package com.example.dailylearn.feature.assessment

internal data class QuizDraft(
    val id: String,
    val questions: List<Question>,
    val answers: List<Int?> = List(questions.size) { null },
    val sample: Boolean = false,
)

internal data class QuizScore(val correct: Int, val total: Int) {
    val percent: Int get() = correct * 100 / total
}

internal data class QuizAttempt(
    val draft: QuizDraft,
    val submittedAtMillis: Long,
    val eventDelivered: Boolean = false,
) {
    val score: QuizScore get() = gradeQuiz(draft)
    val eventId: String get() = "f18-${draft.id}"
}

internal fun gradeQuiz(draft: QuizDraft): QuizScore {
    require(draft.questions.isNotEmpty() && draft.questions.size == draft.answers.size)
    require(draft.questions.all { it.draft.isValid() })
    require(draft.answers.indices.all { index ->
        val answer = draft.answers[index]
        answer == null || answer in draft.questions[index].draft.options.indices
    })
    val correct = draft.questions.indices.count { index ->
        draft.answers[index] == draft.questions[index].draft.correctOption
    }
    return QuizScore(correct, draft.questions.size)
}
