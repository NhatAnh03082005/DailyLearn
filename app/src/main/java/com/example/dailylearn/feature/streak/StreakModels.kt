package com.example.dailylearn.feature.streak

internal enum class PetStage {
    EGG,
    HATCHLING,
    ADULT,
}

internal data class StudyDayRecord(
    val localDateIso: String,
    val sourceFeature: String,
    val recordedAtMillis: Long,
)

internal data class StreakStatus(
    val currentStreakDays: Int,
    val totalStudyDays: Int,
    val isLitToday: Boolean,
    val petStage: PetStage,
    val daysToNextStage: Int,
    val todayLocalDate: String,
)
