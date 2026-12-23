package com.example.dailylearn.feature.community

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.FeatureTopBar
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.core.ui.StudyGlyph
import com.example.dailylearn.core.ui.StudyIcon
import com.example.dailylearn.core.ui.StudyPanel

@Composable
internal fun CommunityFeedScreen(
    viewModel: CommunityViewModel,
    onOpenPost: (String) -> Unit,
    onComposePost: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { FeatureTopBar(stringResource(R.string.viet_community_title), onBack) },
    ) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(insets),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.actor.isGuest) {
                item(key = "guest-notice") {
                    StudyPanel(color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(
                            stringResource(R.string.viet_community_guest_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            item(key = "ask-btn") {
                Button(
                    onClick = {
                        viewModel.prefillComposer(state.selectedSubject, "", "")
                        onComposePost()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.viet_community_ask_btn))
                }
            }

            item(key = "subject-filters") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.selectedSubject == null,
                        onClick = { viewModel.selectSubject(null) },
                        label = { Text(stringResource(R.string.viet_subject_all)) },
                    )
                    CommunitySubjects.ALL.forEach { subject ->
                        FilterChip(
                            selected = state.selectedSubject == subject,
                            onClick = { viewModel.selectSubject(subject) },
                            label = { Text(stringResource(CommunitySubjects.labelRes(subject))) },
                        )
                    }
                }
            }

            state.error?.let { err ->
                item(key = "error") { StudyError(err) }
            }

            if (state.posts.isEmpty()) {
                item(key = "empty") {
                    StudyPanel {
                        Text(stringResource(R.string.viet_community_empty))
                    }
                }
            } else {
                items(state.posts, key = { it.id }) { post ->
                    CommunityPostCard(
                        post = post,
                        onClick = { onOpenPost(post.id) },
                        onToggleLike = { viewModel.toggleLike(post.id) },
                        onShare = { shareCommunityPost(context, post) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CommunityPostCard(
    post: CommunityPost,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onShare: () -> Unit,
) {
    val likeLabel = stringResource(if (post.isLikedByMe) R.string.viet_community_unlike else R.string.viet_community_like)
    val shareLabel = stringResource(R.string.viet_community_share)

    StudyPanel {
        Surface(onClick = onClick, color = MaterialTheme.colorScheme.surface) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${stringResource(CommunitySubjects.labelRes(post.subject))} · ${post.authorName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (post.isResolved) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            shape = MaterialTheme.shapes.extraSmall,
                        ) {
                            Text(
                                stringResource(R.string.viet_community_resolved),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
                Text(post.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    post.body,
                    maxLines = 3,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onToggleLike,
                    modifier = Modifier.semantics { contentDescription = likeLabel },
                ) {
                    StudyIcon(
                        glyph = if (post.isLikedByMe) StudyGlyph.HEART_FILLED else StudyGlyph.HEART,
                        tint = if (post.isLikedByMe) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(post.likeCount.toString(), style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = onClick) {
                    StudyIcon(StudyGlyph.COMMENT, modifier = Modifier.padding(end = 4.dp))
                    Text(post.commentCount.toString())
                }
            }
            IconButton(
                onClick = onShare,
                modifier = Modifier.semantics { contentDescription = shareLabel },
            ) {
                StudyIcon(StudyGlyph.SHARE, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun CommunityComposerScreen(
    viewModel: CommunityViewModel,
    onPublished: (postId: String, wasEditing: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val draft = state.composer
    val isEditing = draft.editingPostId != null

    FeatureScreen(
        stringResource(if (isEditing) R.string.viet_community_edit else R.string.viet_community_ask_btn),
        onBack,
    ) {
        Text(stringResource(R.string.viet_community_post_subject), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CommunitySubjects.ALL.forEach { subject ->
                FilterChip(
                    selected = draft.subject == subject,
                    onClick = { viewModel.updateComposerSubject(subject) },
                    label = { Text(stringResource(CommunitySubjects.labelRes(subject))) },
                )
            }
        }
        OutlinedTextField(
            value = draft.title,
            onValueChange = viewModel::updateComposerTitle,
            label = { Text(stringResource(R.string.viet_community_post_title)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            isError = draft.validationError,
        )
        OutlinedTextField(
            value = draft.body,
            onValueChange = viewModel::updateComposerBody,
            label = { Text(stringResource(R.string.viet_community_post_body)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            isError = draft.validationError,
        )
        if (draft.validationError) {
            Text(
                stringResource(R.string.viet_community_validation_error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        state.error?.let { StudyError(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                enabled = !draft.submitting,
                onClick = { viewModel.publishComposer(onPublished) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(if (isEditing) R.string.viet_save else R.string.viet_community_publish))
            }
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.viet_cancel))
            }
        }
    }
}
