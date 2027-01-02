package com.example.dailylearn.di

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.dailylearn.R
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.profile.Workspace
import com.example.dailylearn.feature.account.session.GuestMode
import com.example.dailylearn.feature.account.session.SessionScope

/** Release composition root (C1). Debug builds open it with `-PappHost=true` to test it on the Emulator Suite. */
@Composable
internal fun AppHost(openPractice: Boolean = false, onPracticeOpened: () -> Unit = {}) {
    val context = LocalContext.current
    val guests = remember(context) { GuestMode(context) }
    val guest = GuestMode.session(stringResource(R.string.guest_name), stringResource(R.string.guest_name))
    if (!FirebaseEnvironment.isConfigured) {
        SessionScope(guest.userId, guest.workspaceId) {
            AppNavigation(guest, null, onSignIn = null, openPractice, onPracticeOpened)
        }
        return
    }
    val workspace = Workspace("ws-default", stringResource(R.string.default_workspace), createdAtMillis = 0L)
    AccountGate(
        defaultWorkspace = workspace,
        guests = guests,
        guestContent = {
            SessionScope(guest.userId, guest.workspaceId) {
                AppNavigation(guest, null, guests::leave, openPractice, onPracticeOpened)
            }
        },
    ) { account ->
        AppNavigation(account.ready.session, account, null, openPractice, onPracticeOpened)
    }
}
