package com.example.dailylearn.debug

import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.di.FlameReminderModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.dailylearn.feature.account.auth.AuthScreen
import com.example.dailylearn.feature.account.auth.AuthViewModel
import com.example.dailylearn.feature.account.profile.Workspace
import com.example.dailylearn.feature.account.session.AccountSessionState
import com.example.dailylearn.feature.account.session.AccountSessionViewModel
import com.example.dailylearn.feature.account.session.SessionScope
import com.example.dailylearn.feature.account.session.SessionViewModelStores

/**
 * F01 entry for builds with `-PfirebaseAuth=true`: sign in first, then open the app for the signed-in user and
 * the active workspace. Each session gets its own ViewModels and navigation state.
 */
@Composable
internal fun AccountGate(fixture: SeminarFixture, openPractice: Boolean = false, onPracticeOpened: () -> Unit = {}) {
    val context = LocalContext.current
    val services = remember { AccountServices.get(context) }
    val sessionModel = viewModel {
        AccountSessionViewModel(
            services.auth,
            services.profiles,
            // The default workspace reuses the sample workspace ID so the local seminar backend accepts it.
            Workspace(fixture.session.workspaceId, fixture.session.workspaceName, createdAtMillis = 0L),
        )
    }
    val stores = viewModel<SessionViewModelStores>()
    val state by sessionModel.state.collectAsStateWithLifecycle()
    when (val current = state) {
        AccountSessionState.Loading -> FeatureScreen(stringResource(R.string.app_name)) {
            CircularProgressIndicator()
            Text(stringResource(R.string.account_loading))
        }
        is AccountSessionState.SignedOut -> {
            LaunchedEffect(Unit) {
                stores.clear()
                withContext(Dispatchers.IO) { FlameReminderModule.activate(context, null) }
            }
            val auth = viewModel(key = "auth-${current.sessionExpired}") {
                AuthViewModel(services.auth, current.sessionExpired)
            }
            AuthScreen(auth)
        }
        is AccountSessionState.Failed -> FeatureScreen(stringResource(R.string.app_name)) {
            StudyError(current.code)
            Button(onClick = sessionModel::retry) { Text(stringResource(R.string.account_retry)) }
            TextButton(onClick = sessionModel::signOut) { Text(stringResource(R.string.account_sign_out)) }
        }
        is AccountSessionState.Ready -> {
            val readyState = rememberUpdatedState(current)
            val integration = remember(services, sessionModel) {
                AccountIntegration(readyState, services, sessionModel::signOut)
            }
            SessionScope(current.session.userId, current.session.workspaceId) {
                val rebased = remember { fixture.rebasedOn(current.session) }
                AppNavHost(rebased, integration, openPractice, onPracticeOpened)
            }
        }
    }
}
