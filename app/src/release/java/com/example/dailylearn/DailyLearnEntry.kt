package com.example.dailylearn

import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.di.PracticeHost
import com.example.dailylearn.feature.flashcard.data.deckStore

@Composable
internal fun DailyLearnEntry(openPractice: Boolean = false, onPracticeOpened: () -> Unit = {}) {
    androidx.compose.runtime.LaunchedEffect(openPractice) { if (openPractice) onPracticeOpened() }
    val context = LocalContext.current
    val guest = remember { StudySession("guest-local", "", "offline", "") }
    PracticeHost(guest, remember { deckStore(context) })
}
