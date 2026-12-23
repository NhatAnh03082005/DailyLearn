package com.example.dailylearn.feature.streak

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal object StreakCalculator {
    const val HATCH_THRESHOLD_DAYS = 1
    const val ADULT_THRESHOLD_DAYS = 7

    private val ISO_DATE_PATTERN = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun localDateIso(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val calendar = Calendar.getInstance(timeZone, Locale.ROOT).apply {
            timeInMillis = epochMillis
        }
        return String.format(
            Locale.ROOT,
            "%04d-%02d-%02d",
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun previousLocalDate(localDateIso: String): String {
        require(ISO_DATE_PATTERN.matches(localDateIso)) { "Expected YYYY-MM-DD, got: $localDateIso" }
        val year = localDateIso.substring(0, 4).toInt()
        val month = localDateIso.substring(5, 7).toInt() - 1
        val day = localDateIso.substring(8, 10).toInt()
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.ROOT).apply {
            clear()
            set(year, month, day, 12, 0, 0)
            add(Calendar.DAY_OF_MONTH, -1)
        }
        return String.format(
            Locale.ROOT,
            "%04d-%02d-%02d",
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH) + 1,
            calendar.get(Calendar.DAY_OF_MONTH),
        )
    }

    fun petStageForTotalDays(totalStudyDays: Int): PetStage = when {
        totalStudyDays >= ADULT_THRESHOLD_DAYS -> PetStage.ADULT
        totalStudyDays >= HATCH_THRESHOLD_DAYS -> PetStage.HATCHLING
        else -> PetStage.EGG
    }

    fun daysToNextStage(totalStudyDays: Int): Int = when {
        totalStudyDays < HATCH_THRESHOLD_DAYS -> HATCH_THRESHOLD_DAYS - totalStudyDays.coerceAtLeast(0)
        totalStudyDays < ADULT_THRESHOLD_DAYS -> ADULT_THRESHOLD_DAYS - totalStudyDays
        else -> 0
    }

    fun isEligibleStudyIgnition(featureId: String, answeredOrReviewedCount: Int): Boolean =
        (featureId == "F13" || featureId == "F18") && answeredOrReviewedCount >= 1

    fun parseUtcTimestampToLocalDate(
        isoUtcTimestamp: String,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): String? {
        val trimmed = isoUtcTimestamp.trim()
        val patterns = arrayOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
        )
        for (pattern in patterns) {
            val format = SimpleDateFormat(pattern, Locale.ROOT).apply {
                isLenient = false
                this.timeZone = TimeZone.getTimeZone("UTC")
            }
            try {
                val parsed = format.parse(trimmed) ?: continue
                return localDateIso(parsed.time, timeZone)
            } catch (_: ParseException) {
                // Try next ISO-8601 UTC pattern.
            }
        }
        return null
    }

    fun calculateStreak(recordedDates: Collection<String>, todayLocalDate: String): StreakStatus {
        val validDates = recordedDates.filter { ISO_DATE_PATTERN.matches(it) }.toHashSet()
        val totalDays = validDates.size
        val isLitToday = todayLocalDate in validDates
        val yesterday = previousLocalDate(todayLocalDate)

        var cursor = when {
            isLitToday -> todayLocalDate
            yesterday in validDates -> yesterday
            else -> null
        }

        var streak = 0
        while (cursor != null && cursor in validDates) {
            streak++
            cursor = previousLocalDate(cursor)
        }

        return StreakStatus(
            currentStreakDays = streak,
            totalStudyDays = totalDays,
            isLitToday = isLitToday,
            petStage = petStageForTotalDays(totalDays),
            daysToNextStage = daysToNextStage(totalDays),
            todayLocalDate = todayLocalDate,
        )
    }
}
