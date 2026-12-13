package com.example.dailylearn.feature.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.ui.CitationLink
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError

@Composable
internal fun AssistantProfilesScreen(
    viewModel: AssistantProfileViewModel,
    documents: List<DocumentMetadata>,
    onInspectProfile: (String) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val draft = state.draft

    FeatureScreen(stringResource(R.string.assistant_profiles_title), onBack) {
        Text(
            stringResource(
                if (draft.editingId == null) R.string.assistant_profile_create
                else R.string.assistant_profile_edit
            ),
            style = MaterialTheme.typography.titleMedium,
        )

        OutlinedTextField(
            value = draft.name,
            onValueChange = viewModel::updateName,
            label = { Text(stringResource(R.string.assistant_profile_name)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = state.validationError,
        )

        Text(stringResource(R.string.assistant_profile_role), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistantRole.entries.forEach { role ->
                FilterChip(
                    selected = draft.role == role,
                    onClick = { viewModel.selectRole(role) },
                    label = { Text(roleLabel(role)) },
                )
            }
        }

        Text(stringResource(R.string.assistant_profile_style), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ResponseStyle.entries.forEach { style ->
                FilterChip(
                    selected = draft.responseStyle == style,
                    onClick = { viewModel.selectResponseStyle(style) },
                    label = { Text(styleLabel(style)) },
                )
            }
        }

        OutlinedTextField(
            value = draft.instructions,
            onValueChange = viewModel::updateInstructions,
            label = { Text(stringResource(R.string.assistant_profile_instructions)) },
            modifier = Modifier.fillMaxWidth(),
        )

        if (documents.isNotEmpty()) {
            Text(stringResource(R.string.assistant_profile_sources), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                documents.forEach { doc ->
                    FilterChip(
                        selected = doc.documentId in draft.allowedDocumentIds,
                        onClick = { viewModel.toggleDocument(doc.documentId) },
                        label = { Text(doc.fileName) },
                    )
                }
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = viewModel::saveProfile) {
                Text(stringResource(R.string.assistant_profile_save))
            }
            if (draft.editingId != null) {
                OutlinedButton(onClick = viewModel::startNewDraft) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }

        if (state.validationError) {
            Text(
                stringResource(R.string.assistant_profile_invalid),
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (state.saveError) {
            Text(
                stringResource(R.string.assistant_profile_save_error),
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (state.savedNotice) {
            Text(
                stringResource(R.string.assistant_profile_saved),
                color = MaterialTheme.colorScheme.primary,
            )
        }

        Text(stringResource(R.string.assistant_profiles_saved_list), style = MaterialTheme.typography.titleMedium)
        if (state.profiles.isEmpty()) {
            Text(stringResource(R.string.assistant_profiles_empty))
        }
        state.profiles.forEach { profile ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.assistant_active_badge, profile.name, profile.currentVersion),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        stringResource(
                            R.string.assistant_profile_meta,
                            roleLabel(profile.role),
                            styleLabel(profile.responseStyle),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (profile.instructions.isNotBlank()) {
                        Text(profile.instructions, style = MaterialTheme.typography.bodySmall)
                    }
                    if (profile.isActive) {
                        Text(
                            stringResource(R.string.assistant_profile_in_use),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!profile.isActive) {
                            Button(onClick = { viewModel.activateProfile(profile.id) }) {
                                Text(stringResource(R.string.assistant_profile_use))
                            }
                        }
                        OutlinedButton(onClick = { viewModel.editProfile(profile) }) {
                            Text(stringResource(R.string.assistant_edit))
                        }
                        OutlinedButton(onClick = { onInspectProfile(profile.id) }) {
                            Text(stringResource(R.string.assistant_test_versions))
                        }
                        TextButton(onClick = { viewModel.deleteProfile(profile.id) }) {
                            Text(stringResource(R.string.assistant_delete))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AssistantTestVersionScreen(
    profileId: String,
    viewModel: AssistantProfileViewModel,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
) {
    LaunchedEffect(profileId) {
        viewModel.inspectProfile(profileId)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val profile = state.profiles.firstOrNull { it.id == profileId }

    FeatureScreen(stringResource(R.string.assistant_test_versions_title), onBack) {
        if (profile == null) {
            Text(stringResource(R.string.assistant_profiles_empty))
            return@FeatureScreen
        }

        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.assistant_active_badge, profile.name, profile.currentVersion),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(
                        R.string.assistant_profile_meta,
                        roleLabel(profile.role),
                        styleLabel(profile.responseStyle),
                    )
                )
            }
        }

        Text(stringResource(R.string.assistant_test_section), style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = state.testState.prompt,
            onValueChange = viewModel::updateTestPrompt,
            label = { Text(stringResource(R.string.chat_message)) },
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                enabled = !state.testState.running,
                onClick = { viewModel.runTest(profile) },
            ) {
                Text(stringResource(R.string.assistant_run_test))
            }
            if (state.testState.running) {
                OutlinedButton(onClick = viewModel::cancelTest) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }

        if (state.testState.running && state.testState.response.isEmpty()) {
            CircularProgressIndicator()
        }
        if (state.testState.response.isNotEmpty()) {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(state.testState.response)
                    state.testState.citations.forEach { CitationLink(it, onOpenCitation) }
                }
            }
        }
        state.testState.error?.let { StudyError(it) }

        Text(stringResource(R.string.assistant_version_history), style = MaterialTheme.typography.titleMedium)
        state.selectedProfileVersions.forEach { version ->
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        stringResource(R.string.assistant_version_item, version.version, version.name),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        stringResource(
                            R.string.assistant_profile_meta,
                            roleLabel(version.role),
                            styleLabel(version.responseStyle),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (version.version == profile.currentVersion && profile.isActive) {
                        Text(
                            stringResource(R.string.assistant_profile_in_use),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    } else {
                        OutlinedButton(onClick = { viewModel.activateVersion(profile.id, version.version) }) {
                            Text(stringResource(R.string.assistant_version_restore))
                        }
                    }
                }
            }
        }
    }
}
