package com.example.dailylearn

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.debug.AppNavHost
import com.example.dailylearn.debug.SeminarFixture
import com.example.dailylearn.di.AccountGate
import com.example.dailylearn.di.AppHost
import com.example.dailylearn.feature.account.profile.Workspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun DailyLearnEntry(openPractice: Boolean = false, onPracticeOpened: () -> Unit = {}) {
    if (BuildConfig.APP_HOST) {
        AppHost(openPractice, onPracticeOpened)
        return
    }
    val assets = LocalContext.current.assets
    val loaded by produceState<Result<SeminarFixture>?>(null, assets) {
        value = withContext(Dispatchers.IO) { runCatching { SeminarFixture.load(assets) } }
    }
    val result = loaded
    val fixture = result?.getOrNull()
    if (fixture != null) {
        if (BuildConfig.FIREBASE_AUTH) {
            // The default workspace reuses the sample workspace ID so the local seminar backend accepts it.
            AccountGate(Workspace(fixture.session.workspaceId, fixture.session.workspaceName, createdAtMillis = 0L)) { account ->
                val rebased = remember { fixture.rebasedOn(account.ready.session) }
                AppNavHost(rebased, account, openPractice, onPracticeOpened)
            }
        }
        else AppNavHost(fixture, openPractice = openPractice, onPracticeOpened = onPracticeOpened)
    } else {
        FeatureScreen(stringResource(R.string.app_name)) {
            if (result == null) CircularProgressIndicator() else StudyError(ErrorCode.UNAVAILABLE)
        }
    }
}
