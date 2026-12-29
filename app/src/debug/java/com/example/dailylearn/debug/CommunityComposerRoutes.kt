package com.example.dailylearn.debug

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.community.domain.CommunityPostRepository
import com.example.dailylearn.feature.community.presentation.CommunityComposerScreen
import com.example.dailylearn.feature.community.presentation.CommunityComposerViewModel

private const val DRAFT_ID_ARGUMENT = "draftId"

internal object CommunityComposerRoute {
    const val NEW = "community/compose"
    const val DRAFT = "$NEW/{$DRAFT_ID_ARGUMENT}"

    fun forDraft(draftId: String): String = "$NEW/${Uri.encode(draftId)}"
}

internal fun NavGraphBuilder.communityComposerRoutes(
    inbox: CommunityDraftInbox,
    posts: CommunityPostRepository,
    activeSession: () -> StudySession?,
    onBack: () -> Unit,
    notice: @Composable () -> String? = { null },
) {
    composable(CommunityComposerRoute.NEW) {
        CommunityComposerDestination(null, inbox, posts, activeSession(), onBack, notice())
    }
    composable(
        CommunityComposerRoute.DRAFT,
        arguments = listOf(navArgument(DRAFT_ID_ARGUMENT) { type = NavType.StringType }),
    ) { entry ->
        CommunityComposerDestination(
            entry.arguments?.getString(DRAFT_ID_ARGUMENT).orEmpty(),
            inbox,
            posts,
            activeSession(),
            onBack,
            notice(),
        )
    }
}

@Composable
private fun CommunityComposerDestination(
    draftId: String?,
    inbox: CommunityDraftInbox,
    posts: CommunityPostRepository,
    session: StudySession?,
    onBack: () -> Unit,
    notice: String?,
) {
    val openedUser = rememberSaveable { session?.userId.orEmpty() }
    val openedWorkspace = rememberSaveable { session?.workspaceId.orEmpty() }
    if (session == null || openedUser.isBlank() || session.userId != openedUser ||
        session.workspaceId != openedWorkspace
    ) {
        if (openedUser.isNotBlank()) LaunchedEffect(Unit) { onBack() }
        FeatureScreen(stringResource(R.string.community_compose_title), onBack) {
            StudyError(ErrorCode.UNAUTHENTICATED)
        }
        return
    }
    val model = viewModel { CommunityComposerViewModel(session, inbox, posts, draftId) }
    CommunityComposerScreen(model, onBack, notice)
}
