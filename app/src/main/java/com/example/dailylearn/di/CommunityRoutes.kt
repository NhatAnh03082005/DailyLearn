package com.example.dailylearn.di

import android.net.Uri
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.example.dailylearn.R
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.domain.CommunityBoard
import com.example.dailylearn.feature.community.domain.ContentType
import com.example.dailylearn.feature.community.domain.ReportTarget
import com.example.dailylearn.feature.community.presentation.CommunityBlocksScreen
import com.example.dailylearn.feature.community.presentation.CommunityComposerScreen
import com.example.dailylearn.feature.community.presentation.CommunityComposerViewModel
import com.example.dailylearn.feature.community.presentation.CommunityDeckLibrary
import com.example.dailylearn.feature.community.presentation.CommunityEditPostScreen
import com.example.dailylearn.feature.community.presentation.CommunityAuthorActions
import com.example.dailylearn.feature.community.presentation.CommunityFeedScreen
import com.example.dailylearn.feature.community.presentation.CommunityFeedViewModel
import com.example.dailylearn.feature.community.presentation.CommunityModerationScreen
import com.example.dailylearn.feature.community.presentation.CommunityLikeButton
import com.example.dailylearn.feature.community.presentation.CommunityShareButton
import com.example.dailylearn.feature.community.presentation.CommunitySaveButton
import com.example.dailylearn.feature.community.presentation.CommunityPublishDeckScreen
import com.example.dailylearn.feature.community.presentation.CommunitySafetyActions
import com.example.dailylearn.feature.community.presentation.CommunitySaveDeckScreen
import com.example.dailylearn.feature.community.presentation.CommunityTermsScreen
import com.example.dailylearn.feature.community.presentation.CommunityThreadScreen

internal const val COMMUNITY_BOARD_ROUTE = "community/board"
internal const val COMMUNITY_TERMS_ROUTE = "$COMMUNITY_BOARD_ROUTE/terms"
private const val COMPOSE = "$COMMUNITY_BOARD_ROUTE/compose"
private const val THREAD = "$COMMUNITY_BOARD_ROUTE/thread"
private const val COMMUNITY_DECKS = "$COMMUNITY_BOARD_ROUTE/decks"
private const val SHARE = "$COMMUNITY_BOARD_ROUTE/share"
private const val BLOCKS = "$COMMUNITY_BOARD_ROUTE/blocks"
private const val MODERATION = "$COMMUNITY_BOARD_ROUTE/moderation"
private const val MINE = "$COMMUNITY_BOARD_ROUTE/mine"
private const val EDIT = "$COMMUNITY_BOARD_ROUTE/edit"
private const val SAVED = "$COMMUNITY_BOARD_ROUTE/saved"

internal fun communityShareRoute(deckId: String) = "$SHARE/${Uri.encode(deckId)}"
private fun communityThreadRoute(postId: String) = "$THREAD/${Uri.encode(postId)}"

internal fun NavGraphBuilder.authenticatedCommunityRoutes(
    session: StudySession,
    inbox: CommunityDraftInbox,
    board: CommunityBoard,
    decks: CommunityDecks,
    navigate: (String) -> Unit,
    onBack: () -> Unit,
    onPractice: () -> Unit,
) {
    val openTerms = { navigate(COMMUNITY_TERMS_ROUTE) }
    composable(COMMUNITY_BOARD_ROUTE) {
        val model = viewModel { CommunityFeedViewModel(session, board) }
        var canModerate by remember(board) { mutableStateOf(false) }
        LaunchedEffect(board) {
            canModerate = try {
                board.canModerate()
            } catch (_: StudyDataException) {
                false
            }
        }
        CommunityFeedScreen(model, { navigate(COMPOSE) }, onBack, postActions = { post ->
            TextButton(onClick = { navigate(communityThreadRoute(post.id)) }) {
                Text(stringResource(R.string.community_thread))
            }
            CommunityLikeButton(board, post, model::refresh)
            CommunityShareButton(board, post.id)
            CommunitySaveButton(board, post.id, post.savedByViewer, model::refresh)
            if (post.authorId != session.userId) {
                CommunitySafetyActions(board, ReportTarget(ContentType.POST, post.id), post.authorId, model::refresh)
            }
        }) {
            FlowRow {
                TextButton(onClick = { navigate(COMMUNITY_DECKS) }) { Text(stringResource(R.string.community_deck_library)) }
                TextButton(onClick = openTerms) { Text(stringResource(R.string.community_terms)) }
                TextButton(onClick = { navigate(BLOCKS) }) { Text(stringResource(R.string.community_blocks)) }
                TextButton(onClick = { navigate(MINE) }) { Text(stringResource(R.string.community_my_posts)) }
                TextButton(onClick = { navigate(SAVED) }) { Text(stringResource(R.string.community_saved_posts)) }
                if (canModerate) TextButton(onClick = { navigate(MODERATION) }) {
                    Text(stringResource(R.string.community_moderation))
                }
            }
        }
    }
    composable(MINE) {
        val model = viewModel {
            CommunityFeedViewModel(session, board) { before -> board.ownedPosts(before) }
        }
        CommunityFeedScreen(model, { navigate(COMPOSE) }, onBack, postActions = { post ->
            CommunityLikeButton(board, post, model::refresh)
            CommunityShareButton(board, post.id)
            CommunitySaveButton(board, post.id, post.savedByViewer, model::refresh)
            CommunityAuthorActions(board, post, { navigate(EDIT + "/" + Uri.encode(post.id)) }, model::refresh)
        })
    }
    composable(EDIT + "/{id}") {
        CommunityEditPostScreen(board, requireNotNull(it.arguments?.getString("id")), onBack)
    }
    composable(SAVED) {
        val model = viewModel {
            CommunityFeedViewModel(session, board) { before -> board.savedPosts(before) }
        }
        CommunityFeedScreen(
            model, { navigate(COMPOSE) }, onBack,
            titleRes = R.string.community_saved_posts,
            postActions = { post ->
                TextButton(onClick = { navigate(communityThreadRoute(post.id)) }) {
                    Text(stringResource(R.string.community_open_original_post))
                }
                CommunityLikeButton(board, post, model::refresh)
                CommunityShareButton(board, post.id)
                CommunitySaveButton(board, post.id, post.savedByViewer, model::refresh)
            },
            unavailableActions = { entry ->
                CommunitySaveButton(board, entry.id, true, model::refresh)
            },
        )
    }
    composable(COMPOSE) {
        val model = viewModel { CommunityComposerViewModel(session, inbox, board) }
        CommunityComposerScreen(model, onBack, onTerms = openTerms)
    }
    composable("$THREAD/{id}") {
        CommunityThreadScreen(board, requireNotNull(it.arguments?.getString("id")), session.userId, openTerms, onBack)
    }
    composable(COMMUNITY_TERMS_ROUTE) { CommunityTermsScreen(board, onBack) }
    composable(BLOCKS) { CommunityBlocksScreen(board, onBack) }
    composable(MODERATION) { CommunityModerationScreen(board, onBack) }
    composable(COMMUNITY_DECKS) {
        CommunityDeckLibrary(board, { navigate("$COMMUNITY_DECKS/${Uri.encode(it)}") }, onBack)
    }
    composable("$COMMUNITY_DECKS/{id}") {
        CommunitySaveDeckScreen(board, requireNotNull(it.arguments?.getString("id")), decks::importDeck,
            onPractice, onBack)
    }
    composable("$SHARE/{id}") {
        CommunityPublishDeckScreen(board, requireNotNull(it.arguments?.getString("id")), decks::read, openTerms, onBack)
    }
}
