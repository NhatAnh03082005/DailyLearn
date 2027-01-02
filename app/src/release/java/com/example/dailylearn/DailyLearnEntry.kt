package com.example.dailylearn

import androidx.compose.runtime.Composable
import com.example.dailylearn.di.AppHost

@Composable
internal fun DailyLearnEntry(openPractice: Boolean = false, onPracticeOpened: () -> Unit = {}) {
    AppHost(openPractice, onPracticeOpened)
}
