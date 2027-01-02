package com.example.dailylearn.debug

import android.net.Uri
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.community.domain.CommunityPostRepository
import com.example.dailylearn.feature.community.presentation.CommunityComposerScreen
import com.example.dailylearn.feature.community.presentation.CommunityComposerViewModel

private const val SOLVER_DRAFT_PATH = "assessment/community-draft"

internal fun solverCommunityDraftRoute(draftId: String): String = "$SOLVER_DRAFT_PATH/${Uri.encode(draftId)}"

internal fun NavGraphBuilder.solverCommunityDraftRoutes(
    session: StudySession,
    inbox: CommunityDraftInbox,
    posts: CommunityPostRepository? = null,
    onTerms: (() -> Unit)? = null,
    onBack: () -> Unit,
) {
    composable(
        "$SOLVER_DRAFT_PATH/{draftId}",
        arguments = listOf(navArgument("draftId") { type = NavType.StringType }),
    ) { entry ->
        val draftId = requireNotNull(entry.arguments?.getString("draftId"))
        val model = viewModel<CommunityComposerViewModel> {
            CommunityComposerViewModel(session, inbox, posts, draftId)
        }
        CommunityComposerScreen(model, onBack, onTerms = onTerms)
    }
}
