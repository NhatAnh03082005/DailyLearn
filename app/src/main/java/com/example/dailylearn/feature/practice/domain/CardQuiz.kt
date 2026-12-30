package com.example.dailylearn.feature.practice.domain

internal data class QuizCard(val id: String, val question: String, val answer: String)

private val spaces = Regex("[\\s\\p{Z}]+")
private fun QuizCard.answerKey() = answer.trim().replace(spaces, " ").lowercase()

internal fun cardQuiz(deckId: String, title: String, cards: List<QuizCard>): Exam? {
    val batch = cards.take(10)
    if (batch.size != 10 || batch.distinctBy { it.id }.size != 10 ||
        batch.any { it.id.isBlank() || it.question.isBlank() || it.answer.isBlank() }
    ) return null
    val distinct = batch.distinctBy { it.answerKey() }
    if (distinct.size < 4) return null

    val questions = batch.map { card ->
        val key = card.answerKey()
        val distractors = distinct.filter { it.answerKey() != key }.shuffled().take(3)
        ExamQuestion(
            id = card.id,
            prompt = card.question,
            options = (distractors + card).shuffled().map { Choice(it.id, it.answer) },
            correctOptionId = card.id,
            cardId = card.id,
        )
    }
    return Exam("cards:$deckId", 1, title, questions, deckId = deckId)
}
