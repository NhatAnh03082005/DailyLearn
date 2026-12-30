package com.example.dailylearn

import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import com.example.dailylearn.di.recordPractice
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.di.PracticeHost
import com.example.dailylearn.feature.flashcard.data.deckStore

@Composable
internal fun DailyLearnEntry(openPractice: Boolean = false, onPracticeOpened: () -> Unit = {}) {
    LaunchedEffect(openPractice) { if (openPractice) onPracticeOpened() }
    val context = LocalContext.current
    val guest = remember { StudySession("guest-local", "", "offline", "") }
    val decks = remember { deckStore(context) }
    LaunchedEffect(guest) { recordPractice(context, guest, decks) { guest.userId } }
    PracticeHost(guest, decks)
}
