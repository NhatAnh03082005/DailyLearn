package com.example.dailylearn.feature.account.profile

import com.example.dailylearn.feature.account.auth.AuthUser
import com.example.dailylearn.feature.account.data.FirestorePaths
import com.example.dailylearn.feature.account.data.int
import com.example.dailylearn.feature.account.data.snapshots
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.account.firebase.awaitWrite
import com.google.firebase.firestore.SetOptions
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class FirestoreProfileRepository(
    private val paths: FirestorePaths,
    private val clock: () -> Long = System::currentTimeMillis,
) : ProfileRepository {
    override fun observeProfile(userId: String): Flow<UserProfile?> = paths.user(userId).snapshots().map { doc ->
        if (!doc.exists()) null else UserProfile(
            userId = userId,
            displayName = doc.getString("displayName").orEmpty(),
            studyGoal = doc.getString("studyGoal").orEmpty(),
            dailyGoalMinutes = doc.int("dailyGoalMinutes") ?: DEFAULT_DAILY_GOAL_MINUTES,
            activeWorkspaceId = doc.getString("activeWorkspaceId"),
        )
    }

    override fun observeWorkspaces(userId: String): Flow<List<Workspace>> =
        paths.workspaces(userId).snapshots().map { snapshot ->
            snapshot.documents.map { doc ->
                Workspace(
                    workspaceId = doc.id,
                    name = doc.getString("name").orEmpty(),
                    createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
                )
            }.sortedBy { it.createdAtMillis }
        }

    override suspend fun ensureAccount(user: AuthUser, defaultWorkspace: Workspace) {
        val userRef = paths.user(user.userId)
        val workspaceRef = paths.workspace(user.userId, defaultWorkspace.workspaceId)
        val profile = userRef.get().await()
        if (!profile.exists()) {
            userRef.set(
                mapOf(
                    "displayName" to user.displayName.ifBlank { user.email.substringBefore('@') },
                    "studyGoal" to "",
                    "dailyGoalMinutes" to DEFAULT_DAILY_GOAL_MINUTES,
                    "activeWorkspaceId" to defaultWorkspace.workspaceId,
                    "createdAtMillis" to clock(),
                    "updatedAtMillis" to clock(),
                ),
                SetOptions.merge(),
            ).awaitWrite()
        }
        if (!workspaceRef.get().await().exists()) {
            workspaceRef.set(
                mapOf(
                    "workspaceId" to defaultWorkspace.workspaceId,
                    "name" to defaultWorkspace.name,
                    "createdAtMillis" to defaultWorkspace.createdAtMillis,
                ),
                SetOptions.merge(),
            ).awaitWrite()
        }
    }

    override suspend fun updateProfile(userId: String, displayName: String, studyGoal: String, dailyGoalMinutes: Int) {
        paths.user(userId).set(
            mapOf(
                "displayName" to displayName.trim(),
                "studyGoal" to studyGoal.trim(),
                "dailyGoalMinutes" to dailyGoalMinutes,
                "updatedAtMillis" to clock(),
            ),
            SetOptions.merge(),
        ).awaitWrite()
    }

    override suspend fun createWorkspace(userId: String, name: String): Workspace {
        val workspace = Workspace("ws-" + UUID.randomUUID().toString().take(12), name.trim(), clock())
        paths.workspace(userId, workspace.workspaceId).set(
            mapOf(
                "workspaceId" to workspace.workspaceId,
                "name" to workspace.name,
                "createdAtMillis" to workspace.createdAtMillis,
            )
        ).awaitWrite()
        return workspace
    }

    override suspend fun renameWorkspace(userId: String, workspaceId: String, name: String) {
        paths.workspace(userId, workspaceId).update("name", name.trim()).awaitWrite()
    }

    override suspend fun switchWorkspace(userId: String, workspaceId: String) {
        paths.user(userId).set(
            mapOf("activeWorkspaceId" to workspaceId, "updatedAtMillis" to clock()),
            SetOptions.merge(),
        ).awaitWrite()
    }

    companion object {
        const val DEFAULT_DAILY_GOAL_MINUTES = 30
    }
}
