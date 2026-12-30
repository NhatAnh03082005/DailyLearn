package com.example.dailylearn

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.debug.AccountGate
import com.example.dailylearn.debug.AppNavHost
import com.example.dailylearn.debug.SeminarFixture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun DailyLearnEntry(openPractice: Boolean = false, onPracticeOpened: () -> Unit = {}) {
    val assets = LocalContext.current.assets
    val loaded by produceState<Result<SeminarFixture>?>(null, assets) {
        value = withContext(Dispatchers.IO) { runCatching { SeminarFixture.load(assets) } }
    }
    val result = loaded
    val fixture = result?.getOrNull()
    if (fixture != null) {
        if (BuildConfig.FIREBASE_AUTH) AccountGate(fixture, openPractice, onPracticeOpened)
        else AppNavHost(fixture, openPractice = openPractice, onPracticeOpened = onPracticeOpened)
    } else {
        FeatureScreen(stringResource(R.string.app_name)) {
            if (result == null) CircularProgressIndicator() else StudyError(ErrorCode.UNAVAILABLE)
        }
    }
}
