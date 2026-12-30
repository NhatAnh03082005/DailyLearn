package com.example.dailylearn.feature.community.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.core.ui.StudyPanel

private enum class ComposerConfirmation { DISCARD, PUBLISH }

internal const val COMMUNITY_BODY_FIELD = "community-body"

@Composable
internal fun CommunityComposerScreen(
    model: CommunityComposerViewModel,
    onBack: () -> Unit,
    notice: String? = null,
    onTerms: (() -> Unit)? = null,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val editing = state as? CommunityComposerUiState.Editing
    var confirmation by rememberSaveable { mutableStateOf<ComposerConfirmation?>(null) }
    val canClose = editing?.isPublishing != true
    val exit: () -> Unit = {
        if (canClose) {
            if (editing != null && editing.original != editing.content) {
                confirmation = ComposerConfirmation.DISCARD
            } else {
                onBack()
            }
        }
    }
    BackHandler(onBack = exit)
    FeatureScreen(stringResource(R.string.community_compose_title), onBack = exit.takeIf { canClose }) {
        notice?.let { Text(it) }
        if (!model.canPublish) Text(stringResource(R.string.community_private_draft_notice))
        when (val current = state) {
            CommunityComposerUiState.Loading -> {
                CircularProgressIndicator()
                Text(stringResource(R.string.community_loading_draft))
            }
            CommunityComposerUiState.Missing -> {
                Text(stringResource(R.string.community_missing_draft))
                Button(onClick = onBack) { Text(stringResource(R.string.back)) }
            }
            is CommunityComposerUiState.LoadError -> {
                StudyError(current.code)
                Button(onClick = model::loadDraft) { Text(stringResource(R.string.community_retry)) }
            }
            is CommunityComposerUiState.Editing -> {
                CommunityPostFields(current, model::changeTitle, model::changeSubject, model::changeBody, model::changeType)
                current.error?.let { StudyError(it) }
                Button(
                    enabled = !current.isPublishing && current.content.body.isNotBlank() &&
                        (model.canPublish || current.content != current.original),
                    onClick = {
                        if (model.canPublish) confirmation = ComposerConfirmation.PUBLISH
                        else model.savePrivateDraft()
                    },
                ) {
                    Text(stringResource(if (model.canPublish) R.string.community_publish else R.string.community_save_private_draft))
                }
                if (model.canPublish && model.hasPrivateDraft) {
                    TextButton(
                        enabled = !current.isPublishing && current.content != current.original &&
                            current.content.body.isNotBlank(),
                        onClick = model::savePrivateDraft,
                    ) { Text(stringResource(R.string.community_save_private_draft)) }
                }
                if (current.error == ErrorCode.FORBIDDEN && onTerms != null) {
                    TextButton(onClick = onTerms) { Text(stringResource(R.string.community_terms)) }
                }
                if (current.isPublishing) {
                    CircularProgressIndicator()
                    Text(stringResource(if (current.savingPrivately) R.string.community_saving_private_draft else R.string.community_publishing))
                }
            }
            CommunityComposerUiState.Published -> {
                Text(stringResource(R.string.community_published))
                Button(onClick = onBack) { Text(stringResource(R.string.community_done)) }
            }
        }
    }

    confirmation?.let { action ->
        val isPublish = action == ComposerConfirmation.PUBLISH
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = {
                Text(stringResource(if (isPublish) R.string.community_confirm_title else R.string.community_discard_title))
            },
            text = {
                val message = when {
                    isPublish -> R.string.community_confirm_message
                    editing?.isNewPost == true -> R.string.community_discard_new_post_message
                    else -> R.string.community_discard_message
                }
                Text(stringResource(message))
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmation = null
                    if (isPublish) model.publishConfirmed() else onBack()
                }) {
                    Text(stringResource(if (isPublish) R.string.community_confirm_publish else R.string.community_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmation = null }) { Text(stringResource(R.string.community_keep_editing)) }
            },
        )
    }
}

@Composable
private fun CommunityPostFields(
    editing: CommunityComposerUiState.Editing,
    onTitleChanged: (String) -> Unit,
    onSubjectChanged: (String) -> Unit,
    onBodyChanged: (String) -> Unit,
    onTypeChanged: (CommunityDraft.PostType) -> Unit,
) {
    val content = editing.content
    StudyPanel {
        if (editing.isNewPost) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CommunityDraft.PostType.entries.forEach { type ->
                    FilterChip(
                        selected = content.type == type,
                        onClick = { onTypeChanged(type) },
                        enabled = !editing.isPublishing,
                        label = { Text(stringResource(type.labelResource)) },
                    )
                }
            }
        } else {
            Text(stringResource(content.type.labelResource))
        }
        OutlinedTextField(
            value = content.title.orEmpty(),
            onValueChange = onTitleChanged,
            label = { Text(stringResource(R.string.community_title_optional)) },
            enabled = !editing.isPublishing,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = content.subject.orEmpty(),
            onValueChange = onSubjectChanged,
            label = { Text(stringResource(R.string.community_subject_optional)) },
            enabled = !editing.isPublishing,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = content.body,
            onValueChange = onBodyChanged,
            label = { Text(stringResource(R.string.community_body)) },
            enabled = !editing.isPublishing,
            minLines = 5,
            modifier = Modifier.fillMaxWidth().testTag(COMMUNITY_BODY_FIELD),
        )
    }
}

internal val CommunityDraft.PostType.labelResource: Int
    get() = when (this) {
        CommunityDraft.PostType.QUESTION -> R.string.community_type_question
        CommunityDraft.PostType.SOLUTION -> R.string.community_type_solution
    }
