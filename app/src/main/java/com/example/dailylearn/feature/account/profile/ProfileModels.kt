package com.example.dailylearn.feature.account.profile

import com.example.dailylearn.feature.account.auth.AuthUser
import com.example.dailylearn.feature.account.data.NameError
import kotlinx.coroutines.flow.Flow

internal data class UserProfile(
    val userId: String,
    val displayName: String,
    val studyGoal: String,
    val dailyGoalMinutes: Int,
    val activeWorkspaceId: String?,
)

internal data class Workspace(
    val workspaceId: String,
    val name: String,
    val createdAtMillis: Long,
)

/** F03 boundary for the profile document and the workspaces that isolate each user's data. */
internal interface ProfileRepository {
    fun observeProfile(userId: String): Flow<UserProfile?>

    fun observeWorkspaces(userId: String): Flow<List<Workspace>>

    /** Creates the profile and the default workspace on first sign-in. Safe to call repeatedly. */
    suspend fun ensureAccount(user: AuthUser, defaultWorkspace: Workspace)

    suspend fun updateProfile(userId: String, displayName: String, studyGoal: String, dailyGoalMinutes: Int)

    suspend fun createWorkspace(userId: String, name: String): Workspace

    suspend fun renameWorkspace(userId: String, workspaceId: String, name: String)

    suspend fun switchWorkspace(userId: String, workspaceId: String)
}

internal object ProfileValidation {
    const val MAX_WORKSPACE_NAME_LENGTH = 40
    const val MAX_GOAL_LENGTH = 200
    val dailyGoalRange = 5..600

    fun workspaceName(name: String, existing: List<Workspace>, ignoreId: String? = null): NameError? =
        NameError.check(name, MAX_WORKSPACE_NAME_LENGTH, existing.filter { it.workspaceId != ignoreId }.map { it.name })

    fun dailyGoal(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in dailyGoalRange }
}

/** Picks the workspace the session should use; falls back to the oldest one if the saved choice is gone. */
internal fun List<Workspace>.activeFor(profile: UserProfile?): Workspace? =
    firstOrNull { it.workspaceId == profile?.activeWorkspaceId } ?: minByOrNull { it.createdAtMillis }
