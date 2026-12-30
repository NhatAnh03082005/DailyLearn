package com.example.dailylearn

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.dailylearn.core.ui.FeatureScreen

@Composable
internal fun DailyLearnEntry(openPractice: Boolean = false, onPracticeOpened: () -> Unit = {}) {
    FeatureScreen(title = stringResource(R.string.app_name)) {
        Text(stringResource(R.string.release_placeholder))
    }
}
