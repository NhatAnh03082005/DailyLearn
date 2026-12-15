package com.example.dailylearn.feature.account.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.feature.account.auth.AuthError
import com.example.dailylearn.feature.account.auth.AuthException
import com.example.dailylearn.feature.account.auth.AuthRepository
import com.example.dailylearn.feature.account.auth.AuthValidation
import com.example.dailylearn.feature.account.auth.FieldError
import com.example.dailylearn.feature.account.data.NameError
import com.example.dailylearn.feature.account.firebase.toErrorCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class ProfileMessage { PROFILE_SAVED, WORKSPACE_CREATED, WORKSPACE_RENAMED, VERIFICATION_SENT, STILL_UNVERIFIED }

internal data class WorkspaceDraft(val workspaceId: String?, val name: String, val error: NameError? = null)

internal data class ProfileUiState(
    val displayName: String,
    val studyGoal: String,
    val dailyGoal: String,
    val displayNameError: FieldError? = null,
    val isDailyGoalInvalid: Boolean = false,
    val isGoalTooLong: Boolean = false,
    val isWorking: Boolean = false,
    val message: ProfileMessage? = null,
    val error: ErrorCode? = null,
    val workspaceDraft: WorkspaceDraft? = null,
)

internal class ProfileViewModel(
    private val userId: String,
    profile: UserProfile,
    private val auth: AuthRepository,
    private val profiles: ProfileRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        ProfileUiState(profile.displayName, profile.studyGoal, profile.dailyGoalMinutes.toString())
    )
    val state = mutableState.asStateFlow()

    fun onDisplayNameChanged(value: String) = mutableState.update { it.copy(displayName = value, displayNameError = null) }
    fun onStudyGoalChanged(value: String) = mutableState.update { it.copy(studyGoal = value, isGoalTooLong = false) }
    fun onDailyGoalChanged(value: String) =
        mutableState.update { it.copy(dailyGoal = value.filter(Char::isDigit).take(3), isDailyGoalInvalid = false) }

    fun onSaveProfile() {
        val current = state.value
        val nameError = AuthValidation.displayName(current.displayName)
        val minutes = ProfileValidation.dailyGoal(current.dailyGoal)
        val goalTooLong = current.studyGoal.trim().length > ProfileValidation.MAX_GOAL_LENGTH
        if (nameError != null || minutes == null || goalTooLong) {
            mutableState.update {
                it.copy(displayNameError = nameError, isDailyGoalInvalid = minutes == null, isGoalTooLong = goalTooLong)
            }
            return
        }
        work(ProfileMessage.PROFILE_SAVED) {
            profiles.updateProfile(userId, current.displayName, current.studyGoal, minutes)
            // The Firebase display name is best effort; the profile document is the source for the app.
            runCatching { auth.updateDisplayName(current.displayName) }
        }
    }

    fun onStartCreateWorkspace() = mutableState.update { it.copy(workspaceDraft = WorkspaceDraft(null, "")) }

    fun onStartRenameWorkspace(workspace: Workspace) =
        mutableState.update { it.copy(workspaceDraft = WorkspaceDraft(workspace.workspaceId, workspace.name)) }

    fun onWorkspaceNameChanged(value: String) =
        mutableState.update { it.copy(workspaceDraft = it.workspaceDraft?.copy(name = value, error = null)) }

    fun onDismissWorkspaceDraft() = mutableState.update { it.copy(workspaceDraft = null) }

    fun onSaveWorkspace(existing: List<Workspace>) {
        val draft = state.value.workspaceDraft ?: return
        val error = ProfileValidation.workspaceName(draft.name, existing, draft.workspaceId)
        if (error != null) {
            mutableState.update { it.copy(workspaceDraft = draft.copy(error = error)) }
            return
        }
        mutableState.update { it.copy(workspaceDraft = null) }
        if (draft.workspaceId == null) {
            work(ProfileMessage.WORKSPACE_CREATED) { profiles.createWorkspace(userId, draft.name) }
        } else {
            work(ProfileMessage.WORKSPACE_RENAMED) { profiles.renameWorkspace(userId, draft.workspaceId, draft.name) }
        }
    }

    /** Switching changes the session, so every feature reopens with the chosen workspace's data only. */
    fun onSwitchWorkspace(workspace: Workspace) = work { profiles.switchWorkspace(userId, workspace.workspaceId) }

    fun onResendVerification() = work(ProfileMessage.VERIFICATION_SENT) { auth.sendEmailVerification() }

    fun onCheckVerification() = work {
        val user = auth.refreshSession()
        if (user?.isEmailVerified == false) mutableState.update { it.copy(message = ProfileMessage.STILL_UNVERIFIED) }
    }

    private fun work(success: ProfileMessage? = null, block: suspend () -> Unit) {
        if (state.value.isWorking) return
        mutableState.update { it.copy(isWorking = true, error = null, message = null) }
        viewModelScope.launch {
            try {
                block()
                mutableState.update { it.copy(isWorking = false, message = success ?: it.message) }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (failure: AuthException) {
                mutableState.update { it.copy(isWorking = false, error = failure.error.toErrorCode()) }
            } catch (failure: Exception) {
                mutableState.update { it.copy(isWorking = false, error = failure.toErrorCode()) }
            }
        }
    }
}

private fun AuthError.toErrorCode(): ErrorCode = when (this) {
    AuthError.OFFLINE -> ErrorCode.OFFLINE
    AuthError.SESSION_EXPIRED -> ErrorCode.UNAUTHENTICATED
    AuthError.TOO_MANY_REQUESTS -> ErrorCode.QUOTA_EXCEEDED
    else -> ErrorCode.UNAVAILABLE
}
