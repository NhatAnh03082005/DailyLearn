package com.example.dailylearn.feature.streak

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.StudyPanel

@Composable
internal fun PetStreakCard(
    status: StreakStatus,
    onStudyNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stageName = when (status.petStage) {
        PetStage.EGG -> stringResource(R.string.viet_pet_stage_egg)
        PetStage.HATCHLING -> stringResource(R.string.viet_pet_stage_hatchling)
        PetStage.ADULT -> stringResource(R.string.viet_pet_stage_adult)
    }
    val flameText = if (status.isLitToday) {
        stringResource(R.string.viet_flame_lit_today)
    } else {
        stringResource(R.string.viet_flame_unlit_today)
    }
    val growthProgress = when (status.petStage) {
        PetStage.EGG -> 0f
        PetStage.HATCHLING -> (status.totalStudyDays.toFloat() / StreakCalculator.ADULT_THRESHOLD_DAYS)
            .coerceIn(0f, 1f)
        PetStage.ADULT -> 1f
    }

    StudyPanel(modifier = modifier, color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DailyLearnPetArt(
                stage = status.petStage,
                isLitToday = status.isLitToday,
                contentDesc = stageName,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StreakFlameBadge(isLitToday = status.isLitToday, label = flameText)
                Text(
                    stringResource(R.string.viet_streak_days, status.currentStreakDays),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    stringResource(R.string.viet_pet_summary, stageName, status.totalStudyDays),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LinearProgressIndicator(
                    progress = { growthProgress },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (status.daysToNextStage == 0) {
                        stringResource(R.string.viet_pet_max_stage)
                    } else {
                        stringResource(R.string.viet_pet_next_stage, status.daysToNextStage)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = onStudyNow) {
                Text(stringResource(R.string.viet_study_now))
            }
        }
    }
}
