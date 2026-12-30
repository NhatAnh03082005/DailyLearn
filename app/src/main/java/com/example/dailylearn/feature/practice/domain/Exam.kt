package com.example.dailylearn.feature.practice.domain

import com.example.dailylearn.core.model.Citation

internal data class Choice(val id: String, val text: String)

internal data class ExamQuestion(
    val id: String,
    val prompt: String,
    val options: List<Choice>,
    val correctOptionId: String,
    val explanation: String = "",
    val citations: List<Citation> = emptyList(),
    val cardId: String? = null,
)

internal data class Exam(
    val id: String,
    val version: Int,
    val title: String,
    val questions: List<ExamQuestion>,
    val ai: Boolean = false,
    val deckId: String? = null,
)
