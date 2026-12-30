package com.example.dailylearn.feature.journey.domain

import kotlinx.coroutines.flow.Flow

internal const val FLAME_REMINDER_CHANNEL = "daily-flame-reminders"

internal data class FlameReminderSettings(val enabled: Boolean = false, val hour: Int = 20, val minute: Int = 0)

internal interface FlameReminderSettingsRepository {
    fun observe(): Flow<FlameReminderSettings>
    suspend fun setEnabled(enabled: Boolean)
    suspend fun setTime(hour: Int, minute: Int)
}
