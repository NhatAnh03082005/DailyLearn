package com.example.dailylearn.feature.quiz

import com.example.dailylearn.core.model.Citation
import java.util.Random

internal data class QuizOption(
    val id: String,
    val text: String,
)

internal data class ApprovedQuestion(
    val questionId: String,
    val topic: String,
    val prompt: String,
    val options: List<QuizOption>,
    val correctOptionId: String,
    val explanation: String,
    val citation: Citation? = null,
) {
    fun optionText(optionId: String?): String? =
        optionId?.let { id -> options.firstOrNull { it.id == id }?.text }
}

internal data class ApprovedQuizPack(
    val packId: String,
    val version: Int,
    val title: String,
    val subject: String,
    val sourceTitle: String,
    val sourceUrl: String,
    val license: String,
    val questions: List<ApprovedQuestion>,
) {
    fun topics(): List<String> = questions.map(ApprovedQuestion::topic).distinct()
}

internal data class QuizAnswerRecord(
    val questionId: String,
    val displayedOptionIds: List<String>,
    val selectedOptionId: String?,
    val correctOptionId: String,
    val isCorrect: Boolean,
)

internal data class QuizGradingResult(
    val correctCount: Int,
    val answeredCount: Int,
    val totalCount: Int,
    val percent: Int,
    val records: List<QuizAnswerRecord>,
    val wrongQuestionIds: List<String>,
    val qualifiesForStudyDay: Boolean,
)

internal data class ApprovedQuizAttempt(
    val attemptId: String,
    val packId: String,
    val packVersion: Int,
    val topicFilter: String?,
    val questions: List<ApprovedQuestion>,
    val answers: List<QuizAnswerRecord>,
    val correctCount: Int,
    val answeredCount: Int,
    val totalCount: Int,
    val submittedAtMillis: Long,
) {
    val percent: Int get() = if (totalCount == 0) 0 else (correctCount * 100) / totalCount
    val wrongAnswers: List<QuizAnswerRecord> get() = answers.filter { !it.isCorrect }
    val qualifiesForStudyDay: Boolean get() = answeredCount >= 1
}

internal data class MistakeEntry(
    val questionId: String,
    val packId: String,
    val packVersion: Int,
    val question: ApprovedQuestion,
    val lastSelectedOptionId: String?,
    val wrongCount: Int,
    val resolved: Boolean,
    val updatedAtMillis: Long,
)

internal fun shuffleQuestionOptions(question: ApprovedQuestion, seed: Long): List<QuizOption> =
    question.options.toMutableList().apply {
        shuffle(Random(seed xor question.questionId.hashCode().toLong()))
    }

/** Grades strictly by stable optionId so shuffling display order never breaks scoring. */
internal fun gradeApprovedQuiz(
    questions: List<ApprovedQuestion>,
    displayedOrders: Map<String, List<String>>,
    selectedOptionIds: Map<String, String?>,
): QuizGradingResult {
    require(questions.isNotEmpty()) { "Quiz must contain at least one question." }
    val records = questions.map { question ->
        val displayed = displayedOrders[question.questionId] ?: question.options.map(QuizOption::id)
        val selected = selectedOptionIds[question.questionId]?.takeIf { chosen ->
            question.options.any { it.id == chosen }
        }
        val isCorrect = selected == question.correctOptionId
        QuizAnswerRecord(
            questionId = question.questionId,
            displayedOptionIds = displayed,
            selectedOptionId = selected,
            correctOptionId = question.correctOptionId,
            isCorrect = isCorrect,
        )
    }
    val correctCount = records.count { it.isCorrect }
    val answeredCount = records.count { it.selectedOptionId != null }
    val totalCount = records.size
    return QuizGradingResult(
        correctCount = correctCount,
        answeredCount = answeredCount,
        totalCount = totalCount,
        percent = (correctCount * 100) / totalCount,
        records = records,
        wrongQuestionIds = records.filterNot { it.isCorrect }.map(QuizAnswerRecord::questionId),
        qualifiesForStudyDay = answeredCount >= 1,
    )
}
