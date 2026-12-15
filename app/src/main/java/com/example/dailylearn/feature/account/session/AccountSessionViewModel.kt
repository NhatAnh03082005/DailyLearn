package com.example.dailylearn.feature.account.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.auth.AuthError
import com.example.dailylearn.feature.account.auth.AuthException
import com.example.dailylearn.feature.account.auth.AuthRepository
import com.example.dailylearn.feature.account.auth.AuthUser
import com.example.dailylearn.feature.account.firebase.toErrorCode
import com.example.dailylearn.feature.account.profile.ProfileRepository
import com.example.dailylearn.feature.account.profile.UserProfile
import com.example.dailylearn.feature.account.profile.Workspace
import com.example.dailylearn.feature.account.profile.activeFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

internal sealed interface AccountSessionState {
    data object Loading : AccountSessionState

    data class SignedOut(val sessionExpired: Boolean) : AccountSessionState

    data class Ready(
        val user: AuthUser,
        val profile: UserProfile,
        val workspaces: List<Workspace>,
        val session: StudySession,
        val isOffline: Boolean,
    ) : AccountSessionState

    data class Failed(val code: ErrorCode) : AccountSessionState
}

/**
 * Turns the Firebase user and the profile document into the [StudySession] that every feature receives.
 * The session changes when the user signs in or out or switches workspace (F03).
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class AccountSessionViewModel(
    private val auth: AuthRepository,
    private val profiles: ProfileRepository,
    private val defaultWorkspace: Workspace,
) : ViewModel() {
    private val sessionExpired = MutableStateFlow(false)
    private val offline = MutableStateFlow(false)
    private val retries = MutableStateFlow(0)

    val state: StateFlow<AccountSessionState> = combine(
        auth.currentUser.map { it?.userId }.distinctUntilChanged(),
        retries,
    ) { userId, _ -> userId }
        .flatMapLatest { userId ->
            if (userId == null) sessionExpired.map { AccountSessionState.SignedOut(it) } else account(userId)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AccountSessionState.Loading)

    init {
        checkSession()
    }

    /** F01 session check: run on start so a deleted, disabled or revoked account cannot keep using the app. */
    fun checkSession() {
        viewModelScope.launch {
            try {
                auth.refreshSession()
                offline.value = false
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (failure: AuthException) {
                when (failure.error) {
                    AuthError.SESSION_EXPIRED -> sessionExpired.value = true
                    AuthError.OFFLINE -> offline.value = true
                    else -> Unit
                }
            }
        }
    }

    fun retry() {
        retries.value += 1
        checkSession()
    }

    fun signOut() {
        sessionExpired.value = false
        auth.signOut()
    }

    private fun account(userId: String): Flow<AccountSessionState> = flow {
        emit(AccountSessionState.Loading)
        val user = auth.currentUser.value ?: return@flow
        profiles.ensureAccount(user, defaultWorkspace)
        sessionExpired.value = false
        emitAll(
            combine(
                auth.currentUser,
                profiles.observeProfile(userId),
                profiles.observeWorkspaces(userId),
                offline,
            ) { current, profile, workspaces, isOffline ->
                val active = workspaces.activeFor(profile)
                if (current == null || profile == null || active == null) {
                    AccountSessionState.Loading
                } else {
                    AccountSessionState.Ready(
                        user = current,
                        profile = profile,
                        workspaces = workspaces,
                        session = StudySession(
                            userId = current.userId,
                            displayName = profile.displayName.ifBlank { current.displayName.ifBlank { current.email } },
                            workspaceId = active.workspaceId,
                            workspaceName = active.name,
                        ),
                        isOffline = isOffline,
                    )
                }
            }
        )
    }.catch { failure ->
        if (failure is CancellationException) throw failure
        emit(AccountSessionState.Failed(failure.toErrorCode()))
    }
}
