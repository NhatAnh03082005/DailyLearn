package com.example.dailylearn.core.model

data class LearningEvent(
    val eventId: String,
    val workspaceId: String,
    val featureId: String,
    val occurredAt: String,
    val topic: String,
)
