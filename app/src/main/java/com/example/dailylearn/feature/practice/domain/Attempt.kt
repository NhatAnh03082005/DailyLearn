package com.example.dailylearn.feature.practice.domain

import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.flow.Flow

internal interface AttemptStore {
    suspend fun history(session: StudySession): List<Attempt>
    suspend fun save(session: StudySession, attempt: Attempt)
    fun pending(session: StudySession): Flow<List<Attempt>>
    suspend fun acknowledge(session: StudySession, id: String)
}

internal data class Attempt(
    val id: String,
    val exam: Exam,
    val startedAtMillis: Long,
    val remainingMillis: Long? = null,
    val index: Int = 0,
    val answers: Map<String, String> = emptyMap(),
    val flags: Set<String> = emptySet(),
    val submittedAtMillis: Long? = null,
    val timeZoneId: String? = null,
) {
    init {
        require(index in exam.questions.indices)
        require(remainingMillis == null || remainingMillis >= 0)
        require((submittedAtMillis == null) == (timeZoneId == null))
        require(answers.all { (questionId, optionId) ->
            exam.questions.any { it.id == questionId && it.options.any { option -> option.id == optionId } }
        })
    }

    val current get() = exam.questions[index]
    val submitted get() = submittedAtMillis != null
    val wrong get() = exam.questions.filter { it.id in answers && answers[it.id] != it.correctOptionId }
    val correct get() = answers.size - wrong.size
    val blank get() = exam.questions.size - answers.size
    val percent get() = correct * 100 / exam.questions.size
    val mistakes get() = if (submitted && exam.deckId == null) wrong else emptyList()

    fun retryExam(question: ExamQuestion): Exam {
        require(question in mistakes)
        return exam.copy(questions = listOf(question))
    }

    fun answer(optionId: String?): Attempt {
        if (submitted) return this
        return copy(answers = if (optionId == null) answers - current.id else answers + (current.id to optionId))
    }

    fun toggleFlag(): Attempt {
        if (submitted) return this
        return copy(flags = if (current.id in flags) flags - current.id else flags + current.id)
    }

    fun elapse(activeMillis: Long, nowMillis: Long, zone: String): Attempt {
        if (submitted || remainingMillis == null) return this
        require(activeMillis >= 0)
        val updated = copy(remainingMillis = (remainingMillis - activeMillis).coerceAtLeast(0))
        return if (updated.remainingMillis == 0L) updated.submit(nowMillis, zone) else updated
    }

    fun submit(nowMillis: Long, zone: String): Attempt =
        if (submitted) this else copy(submittedAtMillis = nowMillis, timeZoneId = zone)
}
