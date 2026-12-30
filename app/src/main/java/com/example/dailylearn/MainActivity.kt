package com.example.dailylearn

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.dailylearn.feature.journey.data.FlameReminders
import com.example.dailylearn.ui.theme.DailyLearnTheme

class MainActivity : ComponentActivity() {
    private var openPractice by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openPractice = savedInstanceState?.getBoolean("pendingPractice") ?: (intent?.action == FlameReminders.OPEN_PRACTICE)
        enableEdgeToEdge()
        setContent {
            DailyLearnTheme {
                DailyLearnEntry(openPractice) { openPractice = false }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == FlameReminders.OPEN_PRACTICE) openPractice = true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("pendingPractice", openPractice)
        super.onSaveInstanceState(outState)
    }
}
