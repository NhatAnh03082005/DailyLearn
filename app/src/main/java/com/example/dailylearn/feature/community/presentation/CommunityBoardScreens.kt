package com.example.dailylearn.feature.community.presentation

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft.PostType
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.FeatureTopBar
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.feature.community.domain.CommunityBoard
import com.example.dailylearn.feature.community.domain.CommunityDeckContent
import com.example.dailylearn.feature.community.domain.CommunityDeckImport
import com.example.dailylearn.feature.community.domain.CommunityPage
import com.example.dailylearn.feature.community.domain.CommunityPost
import com.example.dailylearn.feature.community.domain.CommunityPostContent
import com.example.dailylearn.feature.community.domain.CommunityTerms
import com.example.dailylearn.feature.community.domain.CommunityDeck
import com.example.dailylearn.feature.community.domain.CommunityDeckSummary
import com.example.dailylearn.feature.community.domain.CommunityComment
import com.example.dailylearn.feature.community.domain.ModerationItem
import com.example.dailylearn.feature.community.domain.ContentType
import com.example.dailylearn.feature.community.domain.ModerationStatus
import com.example.dailylearn.feature.community.domain.ReportTarget
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private class CommunityAction(private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<ErrorCode?>(null)
        private set

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                block()
            } catch (failure: StudyDataException) {
                error = failure.code
            } finally {
                busy = false
            }
        }
    }
}

@Composable
private fun rememberAction(): CommunityAction {
    val scope = rememberCoroutineScope()
    return remember(scope) { CommunityAction(scope) }
}

@Composable
private fun ActionFeedback(action: CommunityAction, retry: (() -> Unit)? = null) {
    if (action.busy) CircularProgressIndicator()
    action.error?.let {
        StudyError(it)
        if (retry != null) TextButton(onClick = retry) { Text(stringResource(R.string.community_retry)) }
    }
}

@Composable
internal fun CommunityTermsScreen(board: CommunityBoard, onBack: () -> Unit) {
    val action = rememberAction()
    var terms by remember(board) { mutableStateOf<CommunityTerms?>(null) }
    fun refresh() = action.run { terms = board.terms() }

    LaunchedEffect(board) { refresh() }
    FeatureScreen(stringResource(R.string.community_terms), onBack) {
        terms?.let { current ->
            Text(stringResource(R.string.community_terms_version, current.version))
            Text(stringResource(R.string.community_terms_text))
            if (current.accepted) {
                Text(stringResource(R.string.community_terms_accepted))
            } else {
                Button(enabled = !action.busy, onClick = {
                    action.run {
                        board.acceptTerms(current.version)
                        terms = board.terms()
                    }
                }) { Text(stringResource(R.string.community_terms_accept)) }
            }
        }
        ActionFeedback(action, ::refresh)
    }
}

@Composable
internal fun CommunityDeckLibrary(
    board: CommunityBoard,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    val action = rememberAction()
    var page by remember(board) {
        mutableStateOf<CommunityPage<CommunityDeckSummary>?>(null)
    }
    fun loadMore() = action.run {
        val received = board.decks(page?.next)
        page = received.copy(items = page?.items.orEmpty() + received.items)
    }
    LaunchedEffect(board) { loadMore() }

    Scaffold(topBar = { FeatureTopBar(stringResource(R.string.community_deck_library), onBack) }) { insets ->
        LazyColumn(Modifier.fillMaxSize().padding(insets), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(page?.items.orEmpty(), key = { it.id }) { deck ->
                StudyPanel {
                    Text(deck.title, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.community_deck_metadata, deck.topic, deck.count))
                    TextButton(onClick = { onOpen(deck.id) }) { Text(stringResource(R.string.community_deck_preview)) }
                }
            }
            item {
                if (page?.items?.isEmpty() == true) Text(stringResource(R.string.community_deck_empty))
                ActionFeedback(action, ::loadMore)
                if (page?.next != null && action.error == null) {
                    TextButton(enabled = !action.busy, onClick = ::loadMore) { Text(stringResource(R.string.community_more)) }
                }
            }
        }
    }
}

@Composable
internal fun CommunityDeckPreview(
    content: CommunityDeckContent?,
    title: Int,
    onBack: () -> Unit,
    snapshotVersion: Int? = null,
    actions: @Composable () -> Unit,
) {
    Scaffold(topBar = { FeatureTopBar(stringResource(title), onBack) }) { insets ->
        LazyColumn(Modifier.fillMaxSize().padding(insets), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (content != null) {
                        Text(content.title, style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(R.string.community_deck_metadata, content.topic, content.cards.size))
                        snapshotVersion?.let { Text(stringResource(R.string.community_deck_snapshot_version, it)) }
                    }
                    actions()
                }
            }
            items(content?.cards.orEmpty()) { card ->
                StudyPanel {
                    Text(card.question, style = MaterialTheme.typography.titleMedium)
                    Text(card.answer)
                }
            }
        }
    }
}

@Composable
internal fun CommunitySaveDeckScreen(
    board: CommunityBoard,
    id: String,
    importDeck: suspend (CommunityDeck) -> CommunityDeckImport,
    onPractice: () -> Unit,
    onBack: () -> Unit,
) {
    val action = rememberAction()
    var deck by remember(board, id) { mutableStateOf<CommunityDeck?>(null) }
    var imported by rememberSaveable(id) { mutableStateOf(false) }
    fun load() = action.run { deck = board.deck(id) }
    LaunchedEffect(board, id) { load() }

    CommunityDeckPreview(deck?.content, R.string.community_deck_preview, onBack, snapshotVersion = deck?.version) {
        ActionFeedback(action, if (deck == null) ::load else null)
        deck?.let { current ->
            if (imported) {
                Text(stringResource(R.string.community_deck_added))
                TextButton(onClick = onPractice) { Text(stringResource(R.string.community_deck_practice)) }
            } else {
                Button(enabled = !action.busy, onClick = {
                    action.run {
                        // Recheck that the selected snapshot is still visible before copying.
                        importDeck(board.deck(current.id))
                        imported = true
                    }
                }) { Text(stringResource(R.string.community_deck_add)) }
            }
        }
    }
}

@Composable
internal fun CommunityPublishDeckScreen(
    board: CommunityBoard,
    deckId: String,
    read: suspend (String) -> CommunityDeckContent,
    onTerms: () -> Unit,
    onBack: () -> Unit,
) {
    val action = rememberAction()
    val requestId = rememberSaveable(deckId) { UUID.randomUUID().toString() }
    var content by remember(board, deckId) { mutableStateOf<CommunityDeckContent?>(null) }
    var confirm by remember(board, deckId) { mutableStateOf(false) }
    var published by rememberSaveable(deckId) { mutableStateOf(false) }
    fun load() = action.run { content = read(deckId) }
    LaunchedEffect(board, deckId) { load() }

    CommunityDeckPreview(content, R.string.community_deck_publish, onBack) {
        ActionFeedback(action, if (content == null) ::load else null)
        if (published) {
            Text(stringResource(R.string.community_deck_published))
            TextButton(onClick = onBack) { Text(stringResource(R.string.community_deck_practice)) }
        } else if (content != null) {
            Text(stringResource(R.string.community_deck_public_fields))
            Button(enabled = !action.busy, onClick = { confirm = true }) {
                Text(stringResource(R.string.community_deck_publish))
            }
            if (action.error == ErrorCode.FORBIDDEN) {
                TextButton(onClick = onTerms) { Text(stringResource(R.string.community_terms)) }
            }
        }
    }
    if (confirm) {
        ConfirmCommunityAction(R.string.community_deck_publish, R.string.community_deck_confirm, { confirm = false }) {
            confirm = false
            val snapshot = content ?: return@ConfirmCommunityAction
            action.run {
                board.publishDeck(requestId, snapshot)
                published = true
            }
        }
    }
}

@Composable
internal fun CommunityThreadScreen(
    board: CommunityBoard,
    postId: String,
    uid: String,
    onTerms: () -> Unit,
    onBack: () -> Unit,
) {
    val loading = rememberAction()
    val writing = rememberAction()
    val resolving = rememberAction()
    var page by remember(postId) {
        mutableStateOf<CommunityPage<CommunityComment>?>(null)
    }
    var text by rememberSaveable(postId) { mutableStateOf("") }
    var requestId by rememberSaveable(postId) { mutableStateOf(UUID.randomUUID().toString()) }
    var post by remember(postId) { mutableStateOf<CommunityPost?>(null) }
    var unavailable by remember(postId) { mutableStateOf(false) }
    fun load(more: Boolean = false) = loading.run {
        try {
            if (!more) post = board.post(postId)
            val next = board.comments(postId, if (more) page?.next else null)
            page = if (more) next.copy(items = page?.items.orEmpty() + next.items) else next
        } catch (failure: StudyDataException) {
            if (failure.code != ErrorCode.NOT_FOUND) throw failure
            unavailable = true
            post = null
            page = null
        }
    }
    LaunchedEffect(board, postId) { load() }
    FeatureScreen(stringResource(R.string.community_thread), onBack) {
        if (unavailable) {
            StudyPanel { Text(stringResource(R.string.community_post_unavailable)) }
            return@FeatureScreen
        }
        ActionFeedback(loading, { load() })
        if (page != null) {
            post?.let { current ->
                CommunityPostCard(current.content, resolved = current.resolved) {
                    if (current.authorId == uid) {
                        CommunityResolveButton(board, current, resolving) { resolved ->
                            post = current.copy(resolved = resolved)
                        }
                    }
                }
            }
            ActionFeedback(resolving)
            Text(stringResource(R.string.community_comments), style = MaterialTheme.typography.titleMedium)
            if (page?.items?.isEmpty() == true) Text(stringResource(R.string.community_comments_empty))
            page?.items.orEmpty().forEach { comment ->
                StudyPanel {
                    Text(comment.body)
                    if (comment.authorId != uid) {
                        CommunitySafetyActions(board, ReportTarget(ContentType.COMMENT, comment.id), comment.authorId) {
                            load()
                        }
                    }
                }
            }
            if (page?.next != null) TextButton(enabled = !loading.busy, onClick = { load(true) }) {
                Text(stringResource(R.string.community_more))
            }
            OutlinedTextField(text, { text = it }, enabled = !writing.busy, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.community_comment_hint)) })
            Button(enabled = text.isNotBlank() && !writing.busy && !loading.busy, onClick = {
                val body = text.trim()
                writing.run {
                    board.comment(postId, requestId, body)
                    text = ""
                    requestId = UUID.randomUUID().toString()
                    load()
                }
            }) { Text(stringResource(R.string.community_send_comment)) }
            if (writing.error == ErrorCode.FORBIDDEN) {
                TextButton(onClick = onTerms) { Text(stringResource(R.string.community_terms)) }
            }
            ActionFeedback(writing)
        }
    }
}

private enum class SafetyAction { REPORT, BLOCK }

@Composable
internal fun CommunitySafetyActions(
    board: CommunityBoard,
    target: ReportTarget,
    author: String,
    onRefresh: () -> Unit,
) {
    val action = rememberAction()
    var confirmation by rememberSaveable(target.id) { mutableStateOf<SafetyAction?>(null) }
    var notice by rememberSaveable(target.id) { mutableStateOf<Int?>(null) }
    FlowRow {
        TextButton(enabled = !action.busy, onClick = { confirmation = SafetyAction.REPORT }) {
            Text(stringResource(R.string.community_report))
        }
        TextButton(enabled = !action.busy, onClick = { confirmation = SafetyAction.BLOCK }) {
            Text(stringResource(R.string.community_block))
        }
    }
    notice?.let { Text(stringResource(it)) }
    ActionFeedback(action)
    confirmation?.let { pending ->
        val reporting = pending == SafetyAction.REPORT
        ConfirmCommunityAction(
            if (reporting) R.string.community_report else R.string.community_block,
            if (reporting) R.string.community_report_confirm else R.string.community_block_confirm,
            { confirmation = null },
        ) {
            confirmation = null
            action.run {
                if (reporting) {
                    val result = board.report(target)
                    notice = if (result.alreadyReported) R.string.community_report_duplicate else R.string.community_report_sent
                    if (result.status != ModerationStatus.VISIBLE) onRefresh()
                } else {
                    board.setBlocked(author, true)
                    onRefresh()
                }
            }
        }
    }
}



@Composable
internal fun CommunityLikeButton(
    board: CommunityBoard,
    post: CommunityPost,
    onChanged: () -> Unit,
) {
    val action = rememberAction()
    TextButton(enabled = !action.busy, onClick = {
        action.run {
            board.toggleLike(post.id, !post.likedByViewer)
            onChanged()
        }
    }) {
        Text(stringResource(
            if (post.likedByViewer) R.string.community_unlike else R.string.community_like,
            post.likeCount,
        ))
    }
    ActionFeedback(action)
}

@Composable
internal fun CommunitySaveButton(
    board: CommunityBoard,
    postId: String,
    saved: Boolean,
    onChanged: () -> Unit,
) {
    val action = rememberAction()
    TextButton(enabled = !action.busy, onClick = {
        action.run {
            board.toggleSave(postId, !saved)
            onChanged()
        }
    }) {
        Text(stringResource(if (saved) R.string.community_unsave else R.string.community_save))
    }
    ActionFeedback(action)
}

@Composable
internal fun CommunityShareButton(board: CommunityBoard, postId: String) {
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.community_share_title)
    val action = rememberAction()
    TextButton(enabled = !action.busy, onClick = {
        action.run {
            val content = board.post(postId).content
            val text = buildString {
                append(content.title.orEmpty().ifBlank { shareTitle })
                content.subject?.takeIf { it.isNotBlank() }?.let { append("\n").append(it) }
                append("\n\n").append(content.body)
            }
            context.startActivity(Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                },
                shareTitle,
            ))
        }
    }) { Text(stringResource(R.string.community_share)) }
    if (action.error == ErrorCode.NOT_FOUND) Text(stringResource(R.string.community_post_unavailable))
    else ActionFeedback(action)
}


@Composable
internal fun CommunityEditPostScreen(
    board: CommunityBoard,
    postId: String,
    onBack: () -> Unit,
) {
    val action = rememberAction()
    var post by remember(board, postId) { mutableStateOf<CommunityPost?>(null) }
    var title by rememberSaveable(postId) { mutableStateOf("") }
    var subject by rememberSaveable(postId) { mutableStateOf("") }
    var body by rememberSaveable(postId) { mutableStateOf("") }
    fun load() = action.run {
        val loaded = board.post(postId)
        post = loaded
        title = loaded.content.title.orEmpty()
        subject = loaded.content.subject.orEmpty()
        body = loaded.content.body
    }
    LaunchedEffect(board, postId) { load() }
    FeatureScreen(stringResource(R.string.community_edit_post), onBack) {
        ActionFeedback(action, if (post == null) ::load else null)
        post?.let { current ->
            OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.community_title_optional)) })
            OutlinedTextField(subject, { subject = it }, label = { Text(stringResource(R.string.community_subject_optional)) })
            OutlinedTextField(body, { body = it }, label = { Text(stringResource(R.string.community_body)) },
                minLines = 5, modifier = Modifier.fillMaxWidth())
            Button(enabled = !action.busy && body.isNotBlank(), onClick = {
                action.run {
                    board.editPost(
                        postId,
                        CommunityPostContent(current.content.type, body.trim(), title.trim().ifEmpty { null },
                            subject.trim().ifEmpty { null }),
                    )
                    onBack()
                }
            }) { Text(stringResource(R.string.community_save_changes)) }
        }
    }
}

@Composable
internal fun CommunityAuthorActions(
    board: CommunityBoard,
    post: CommunityPost,
    onEdit: () -> Unit,
    onChanged: () -> Unit,
) {
    val action = rememberAction()
    var confirmDelete by rememberSaveable(post.id) { mutableStateOf(false) }
    FlowRow {
        TextButton(enabled = !action.busy, onClick = onEdit) {
            Text(stringResource(R.string.community_edit))
        }
        TextButton(enabled = !action.busy, onClick = { confirmDelete = true }) {
            Text(stringResource(R.string.community_delete))
        }
        CommunityResolveButton(board, post, action) { onChanged() }
    }
    ActionFeedback(action)
    if (confirmDelete) {
        ConfirmCommunityAction(
            R.string.community_delete,
            R.string.community_delete_confirm,
            { confirmDelete = false },
        ) {
            confirmDelete = false
            action.run {
                board.deletePost(post.id)
                onChanged()
            }
        }
    }
}

@Composable
private fun CommunityResolveButton(
    board: CommunityBoard,
    post: CommunityPost,
    action: CommunityAction,
    onResolved: (Boolean) -> Unit,
) {
    if (post.content.type != PostType.QUESTION) return
    TextButton(enabled = !action.busy, onClick = {
        action.run { onResolved(board.setResolved(post.id, !post.resolved)) }
    }) {
        val label = if (post.resolved) R.string.community_mark_unresolved else R.string.community_mark_resolved
        Text(stringResource(label))
    }
}

@Composable
internal fun CommunityBlocksScreen(board: CommunityBoard, onBack: () -> Unit) {
    val action = rememberAction()
    var ids by remember(board) { mutableStateOf<List<String>?>(null) }
    fun load() = action.run { ids = board.blockedUsers() }
    LaunchedEffect(board) { load() }
    FeatureScreen(stringResource(R.string.community_blocks), onBack) {
        ActionFeedback(action, ::load)
        if (ids?.isEmpty() == true) Text(stringResource(R.string.community_blocks_empty))
        ids.orEmpty().forEach { id ->
            StudyPanel {
                Text(id)
                TextButton(enabled = !action.busy, onClick = {
                    action.run {
                        board.setBlocked(id, false)
                        ids = board.blockedUsers()
                    }
                }) { Text(stringResource(R.string.community_unblock)) }
            }
        }
    }
}

@Composable
internal fun CommunityModerationScreen(board: CommunityBoard, onBack: () -> Unit) {
    val action = rememberAction()
    var queue by remember(board) { mutableStateOf<List<ModerationItem>?>(null) }
    fun load() = action.run { queue = board.reviewQueue() }
    LaunchedEffect(board) { load() }
    FeatureScreen(stringResource(R.string.community_moderation), onBack) {
        ActionFeedback(action, ::load)
        if (queue?.isEmpty() == true) Text(stringResource(R.string.community_moderation_empty))
        queue.orEmpty().forEach { item ->
            StudyPanel {
                Text(item.body ?: item.target.id)
                FlowRow {
                    listOf(ModerationStatus.VISIBLE to R.string.community_restore,
                        ModerationStatus.REMOVED to R.string.community_remove).forEach { (status, label) ->
                        TextButton(enabled = !action.busy, onClick = {
                            action.run {
                                board.resolve(item.target, status)
                                queue = board.reviewQueue()
                            }
                        }) { Text(stringResource(label)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfirmCommunityAction(title: Int, message: Int, onCancel: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.community_confirm)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.community_cancel)) } },
    )
}
