package com.example.dailylearn.feature.community.presentation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.domain.model.community.CommunityDraft.PostType
import com.example.dailylearn.core.ui.FeatureTopBar
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.feature.community.domain.CommunityPost
import com.example.dailylearn.feature.community.domain.CommunityPostContent
import com.example.dailylearn.feature.community.domain.UnavailableSavedPost

@Composable
internal fun CommunityFeedScreen(
    model: CommunityFeedViewModel,
    onNewPost: () -> Unit,
    onBack: () -> Unit,
    postActions: @Composable (CommunityPost) -> Unit = {},
    @StringRes titleRes: Int = R.string.community_feed_title,
    unavailableActions: @Composable (UnavailableSavedPost) -> Unit = {},
    extraActions: @Composable () -> Unit = {},
) {
    val state by model.state.collectAsStateWithLifecycle()
    var subject by rememberSaveable { mutableStateOf("") }
    LifecycleStartEffect(model) {
        model.refresh()
        onStopOrDispose {}
    }
    Scaffold(topBar = { FeatureTopBar(stringResource(titleRes), onBack) }) { insets ->
        Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        extraActions()
                        Button(onClick = onNewPost) { Text(stringResource(R.string.community_new_post)) }
                        OutlinedTextField(
                            value = subject,
                            onValueChange = { subject = it },
                            label = { Text(stringResource(R.string.community_filter_subject)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                when (val current = state) {
                    CommunityFeedState.Loading -> item { CircularProgressIndicator() }
                    is CommunityFeedState.Failed -> item {
                        StudyPanel {
                            StudyError(current.code)
                            Button(onClick = model::refresh) { Text(stringResource(R.string.community_retry)) }
                        }
                    }
                    is CommunityFeedState.Ready -> {
                        val query = subject.trim()
                        val visible = current.items.filter { entry ->
                            query.isEmpty() || (entry is CommunityPost &&
                                entry.content.subject.orEmpty().contains(query, ignoreCase = true))
                        }
                        if (visible.isEmpty()) {
                            item {
                                Text(stringResource(
                                    if (query.isEmpty()) R.string.community_feed_empty else R.string.community_no_matches,
                                ))
                            }
                        }
                        items(visible, key = { entry ->
                            when (entry) {
                                is CommunityPost -> "${entry.authorId}:${entry.id}"
                                is UnavailableSavedPost -> entry.id
                            }
                        }) { entry ->
                            when (entry) {
                                is CommunityPost -> CommunityPostCard(entry.content, resolved = entry.resolved) {
                                    postActions(entry)
                                }
                                is UnavailableSavedPost -> StudyPanel {
                                    Text(stringResource(R.string.community_post_unavailable))
                                    unavailableActions(entry)
                                }
                            }
                        }
                        if (current.next != null) item {
                            current.pageError?.let { StudyError(it) }
                            TextButton(
                                enabled = !current.loadingMore, onClick = model::more,
                            ) { Text(stringResource(R.string.community_more)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CommunityPostCard(
    content: CommunityPostContent,
    resolved: Boolean = false,
    actions: @Composable () -> Unit = {},
) {
    StudyPanel {
        val type = stringResource(content.type.labelResource)
        Text(
            content.subject?.let { stringResource(R.string.community_post_type_and_subject, type, it) } ?: type,
            style = MaterialTheme.typography.labelLarge,
        )
        content.title?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        }
        Text(content.body)
        if (resolved && content.type == PostType.QUESTION) Text(stringResource(R.string.community_resolved))
        actions()
    }
}
