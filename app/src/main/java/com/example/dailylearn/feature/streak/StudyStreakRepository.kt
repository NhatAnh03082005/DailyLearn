package com.example.dailylearn.feature.streak

import com.example.dailylearn.core.model.LearningEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.TimeZone

internal class StudyStreakRepository(
    private val dao: StudyDayDao,
) {
    suspend fun recordStudyDay(
        profileId: String,
        sourceFeature: String,
        occurredAtMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Boolean {
        if (profileId.isBlank() || (sourceFeature != "F13" && sourceFeature != "F18")) return false
        val localDate = StreakCalculator.localDateIso(occurredAtMillis, timeZone)
        val inserted = dao.recordDay(
            StudyDayEntity(
                profileId = profileId,
                localDateIso = localDate,
                sourceFeature = sourceFeature,
                recordedAtMillis = occurredAtMillis,
            )
        )
        return inserted != -1L
    }

    suspend fun recordLocalDate(
        profileId: String,
        localDateIso: String,
        sourceFeature: String,
        recordedAtMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (profileId.isBlank() || (sourceFeature != "F13" && sourceFeature != "F18")) return false
        val inserted = dao.recordDay(
            StudyDayEntity(
                profileId = profileId,
                localDateIso = localDateIso,
                sourceFeature = sourceFeature,
                recordedAtMillis = recordedAtMillis,
            )
        )
        return inserted != -1L
    }

    suspend fun syncFromLearningEvents(
        profileId: String,
        events: List<LearningEvent>,
        timeZone: TimeZone = TimeZone.getDefault(),
    ) {
        if (profileId.isBlank() || events.isEmpty()) return
        val now = System.currentTimeMillis()
        val deduped = linkedMapOf<String, StudyDayEntity>()
        for (event in events) {
            if (event.featureId != "F13" && event.featureId != "F18") continue
            val localDate = StreakCalculator.parseUtcTimestampToLocalDate(event.occurredAt, timeZone)
                ?: continue
            deduped.putIfAbsent(
                localDate,
                StudyDayEntity(
                    profileId = profileId,
                    localDateIso = localDate,
                    sourceFeature = event.featureId,
                    recordedAtMillis = now,
                ),
            )
        }
        if (deduped.isNotEmpty()) {
            dao.recordDays(deduped.values.toList())
        }
    }

    fun observeStatus(
        profileId: String,
        todayProvider: () -> String = { StreakCalculator.localDateIso(System.currentTimeMillis()) },
    ): Flow<StreakStatus> = dao.observeDates(profileId).map { dates ->
        StreakCalculator.calculateStreak(dates, todayProvider())
    }
}
