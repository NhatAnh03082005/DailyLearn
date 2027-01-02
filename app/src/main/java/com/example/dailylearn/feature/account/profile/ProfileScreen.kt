package com.example.dailylearn.feature.account.profile

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.account.auth.AuthUser
import com.example.dailylearn.feature.account.auth.message
import com.example.dailylearn.feature.account.library.message

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileScreen(
    model: ProfileViewModel,
    user: AuthUser,
    workspaces: List<Workspace>,
    activeWorkspaceId: String,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    extras: @Composable () -> Unit = {},
) {
    val state by model.state.collectAsStateWithLifecycle()
    FeatureScreen(stringResource(R.string.profile_title), onBack) {
        Text(user.email, style = MaterialTheme.typography.titleMedium)
        if (user.isEmailVerified) {
            Text(stringResource(R.string.profile_verified), color = MaterialTheme.colorScheme.primary)
        } else {
            Text(stringResource(R.string.account_unverified_banner), color = MaterialTheme.colorScheme.error)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = model::onResendVerification, enabled = !state.isWorking) {
                    Text(stringResource(R.string.profile_resend_verification))
                }
                TextButton(onClick = model::onCheckVerification, enabled = !state.isWorking) {
                    Text(stringResource(R.string.profile_check_verification))
                }
            }
        }
        if (state.isWorking) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.error?.let { StudyError(it) }
        state.message?.let { Text(stringResource(it.text())) }

        Text(stringResource(R.string.profile_section_profile), style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = state.displayName,
            onValueChange = model::onDisplayNameChanged,
            label = { Text(stringResource(R.string.account_display_name)) },
            isError = state.displayNameError != null,
            supportingText = state.displayNameError?.let { { Text(stringResource(it.message())) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.studyGoal,
            onValueChange = model::onStudyGoalChanged,
            label = { Text(stringResource(R.string.profile_study_goal)) },
            isError = state.isGoalTooLong,
            supportingText = {
                Text(
                    if (state.isGoalTooLong) stringResource(R.string.account_field_too_long) else
                        stringResource(R.string.profile_study_goal_hint)
                )
            },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.dailyGoal,
            onValueChange = model::onDailyGoalChanged,
            label = { Text(stringResource(R.string.profile_daily_goal)) },
            isError = state.isDailyGoalInvalid,
            supportingText = {
                Text(
                    stringResource(
                        R.string.profile_daily_goal_range,
                        ProfileValidation.dailyGoalRange.first,
                        ProfileValidation.dailyGoalRange.last,
                    )
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = model::onSaveProfile, enabled = !state.isWorking) {
            Text(stringResource(R.string.profile_save))
        }

        HorizontalDivider()
        Text(stringResource(R.string.profile_section_workspaces), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.profile_workspaces_hint))
        workspaces.forEach { workspace ->
            val isActive = workspace.workspaceId == activeWorkspaceId
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(workspace.name, style = MaterialTheme.typography.titleMedium)
                    if (isActive) Text(stringResource(R.string.profile_workspace_active), color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isActive) {
                            TextButton(onClick = { model.onSwitchWorkspace(workspace) }, enabled = !state.isWorking) {
                                Text(stringResource(R.string.profile_workspace_switch))
                            }
                        }
                        TextButton(onClick = { model.onStartRenameWorkspace(workspace) }, enabled = !state.isWorking) {
                            Text(stringResource(R.string.profile_workspace_rename))
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = model::onStartCreateWorkspace, enabled = !state.isWorking) {
            Text(stringResource(R.string.profile_workspace_create))
        }

        extras()

        HorizontalDivider()
        Button(onClick = onSignOut) { Text(stringResource(R.string.account_sign_out)) }
    }

    state.workspaceDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = model::onDismissWorkspaceDraft,
            title = {
                Text(
                    stringResource(
                        if (draft.workspaceId == null) R.string.profile_workspace_create else R.string.profile_workspace_rename
                    )
                )
            },
            text = {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = model::onWorkspaceNameChanged,
                    label = { Text(stringResource(R.string.profile_workspace_name)) },
                    isError = draft.error != null,
                    supportingText = draft.error?.let { { Text(stringResource(it.message())) } },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = { model.onSaveWorkspace(workspaces) }) { Text(stringResource(R.string.account_save)) }
            },
            dismissButton = {
                TextButton(onClick = model::onDismissWorkspaceDraft) { Text(stringResource(R.string.account_cancel)) }
            },
        )
    }
}

@StringRes
private fun ProfileMessage.text(): Int = when (this) {
    ProfileMessage.PROFILE_SAVED -> R.string.profile_message_saved
    ProfileMessage.WORKSPACE_CREATED -> R.string.profile_message_workspace_created
    ProfileMessage.WORKSPACE_RENAMED -> R.string.profile_message_workspace_renamed
    ProfileMessage.VERIFICATION_SENT -> R.string.profile_message_verification_sent
    ProfileMessage.STILL_UNVERIFIED -> R.string.profile_message_still_unverified
}
