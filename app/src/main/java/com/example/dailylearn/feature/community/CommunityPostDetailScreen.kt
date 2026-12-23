package com.example.dailylearn.feature.community

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.core.ui.StudyGlyph
import com.example.dailylearn.core.ui.StudyIcon
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudySection

@Composable
internal fun CommunityPostDetailScreen(
    postId: String,
    viewModel: CommunityViewModel,
    onEditPost: (CommunityPost) -> Unit,
    onBack: () -> Unit,
) {
    LaunchedEffect(postId) { viewModel.openPost(postId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val post = state.selectedPost
    var showReportDialog by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("") }

    FeatureScreen(stringResource(R.string.viet_community_title), onBack) {
        if (state.reportSubmitted) {
            StudyPanel(color = MaterialTheme.colorScheme.tertiaryContainer) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.viet_community_reported))
                    TextButton(onClick = viewModel::clearReportNotice) {
                        Text(stringResource(R.string.viet_cancel))
                    }
                }
            }
        }
        state.error?.let { StudyError(it) }
        if (post == null) {
            Text(stringResource(R.string.viet_community_empty))
            return@FeatureScreen
        }

        val isAuthor = post.authorId == state.actor.userId
        StudyPanel {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${stringResource(CommunitySubjects.labelRes(post.subject))} · ${post.authorName}",
                    style = MaterialTheme.typography.labelLarge,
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
            Text(post.title, style = MaterialTheme.typography.headlineSmall)
            Text(post.body, style = MaterialTheme.typography.bodyLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { viewModel.toggleLike(post.id) }) {
                    StudyIcon(
                        glyph = if (post.isLikedByMe) StudyGlyph.HEART_FILLED else StudyGlyph.HEART,
                        tint = if (post.isLikedByMe) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                    Text(
                        "${stringResource(if (post.isLikedByMe) R.string.viet_community_unlike else R.string.viet_community_like)} (${post.likeCount})"
                    )
                }
                OutlinedButton(onClick = { shareCommunityPost(context, post) }) {
                    StudyIcon(StudyGlyph.SHARE, modifier = Modifier.padding(end = 6.dp))
                    Text(stringResource(R.string.viet_community_share))
                }
                if (!isAuthor) {
                    TextButton(onClick = { showReportDialog = true }) {
                        StudyIcon(StudyGlyph.FLAG, modifier = Modifier.padding(end = 4.dp))
                        Text(stringResource(R.string.viet_community_report))
                    }
                }
            }
            if (isAuthor) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.toggleResolved(post) }) {
                        Text(
                            stringResource(
                                if (post.isResolved) R.string.viet_community_reopen
                                else R.string.viet_community_mark_resolved
                            )
                        )
                    }
                    OutlinedButton(onClick = {
                        viewModel.startEditPost(post)
                        onEditPost(post)
                    }) { Text(stringResource(R.string.viet_community_edit)) }
                    TextButton(
                        enabled = !state.deleting,
                        onClick = { viewModel.deletePost(post.id, onBack) },
                    ) {
                        Text(stringResource(R.string.viet_community_delete))
                    }
                }
            }
        }

        StudySection(stringResource(R.string.viet_community_comments, state.comments.size))
        state.comments.forEach { comment ->
            StudyPanel {
                Text(comment.authorName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(comment.body, style = MaterialTheme.typography.bodyMedium)
            }
        }

        OutlinedTextField(
            value = state.commentDraft,
            onValueChange = viewModel::updateCommentDraft,
            label = { Text(stringResource(R.string.viet_community_comment_hint)) },
            modifier = Modifier.fillMaxWidth(),
            isError = state.commentError,
        )
        if (state.commentError) {
            Text(
                stringResource(R.string.viet_community_comment_error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Button(
            enabled = !state.commentSubmitting,
            onClick = { viewModel.postComment(post.id) },
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.viet_community_comment_send))
        }
    }

    if (showReportDialog && post != null) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text(stringResource(R.string.viet_community_report_title)) },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it },
                    label = { Text(stringResource(R.string.viet_community_report_reason)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.reportPost(post.id, reportReason)
                    reportReason = ""
                    showReportDialog = false
                }) { Text(stringResource(R.string.viet_community_report)) }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text(stringResource(R.string.viet_cancel))
                }
            },
        )
    }
}
