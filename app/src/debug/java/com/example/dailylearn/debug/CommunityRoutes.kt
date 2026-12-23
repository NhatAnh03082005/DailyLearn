package com.example.dailylearn.debug

import android.net.Uri
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.dailylearn.feature.community.CommunityComposerScreen
import com.example.dailylearn.feature.community.CommunityFeedScreen
import com.example.dailylearn.feature.community.CommunityPostDetailScreen
import com.example.dailylearn.feature.community.CommunityViewModel

internal fun NavGraphBuilder.communityRoutes(
    route: String,
    viewModel: CommunityViewModel,
    onBack: () -> Unit,
    navigate: (String) -> Unit,
) {
    composable(route) {
        CommunityFeedScreen(
            viewModel = viewModel,
            onOpenPost = { id -> navigate("community/post/${Uri.encode(id)}") },
            onComposePost = { navigate("community/compose") },
            onBack = onBack,
        )
    }

    composable(
        "community/compose?subject={subject}&title={title}&body={body}",
        arguments = listOf(
            navArgument("subject") { type = NavType.StringType; defaultValue = "" },
            navArgument("title") { type = NavType.StringType; defaultValue = "" },
            navArgument("body") { type = NavType.StringType; defaultValue = "" },
        ),
    ) { entry ->
        val args = entry.arguments
        val subject = args?.getString("subject").orEmpty()
        val title = args?.getString("title").orEmpty()
        val body = args?.getString("body").orEmpty()
        var prefilled by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(subject, title, body) {
            if (!prefilled && (title.isNotBlank() || body.isNotBlank())) {
                viewModel.prefillComposer(subject, title, body)
                prefilled = true
            }
        }
        CommunityComposerScreen(
            viewModel = viewModel,
            onPublished = { postId, wasEditing ->
                onBack()
                if (!wasEditing) {
                    navigate("community/post/${Uri.encode(postId)}")
                }
            },
            onBack = onBack,
        )
    }

    composable(
        "community/post/{postId}",
        arguments = listOf(navArgument("postId") { type = NavType.StringType }),
    ) { entry ->
        val postId = requireNotNull(entry.arguments).getString("postId").orEmpty()
        CommunityPostDetailScreen(
            postId = postId,
            viewModel = viewModel,
            onEditPost = { navigate("community/compose") },
            onBack = onBack,
        )
    }
}

internal fun communityComposeRoute(subject: String, title: String, body: String): String =
    "community/compose?subject=${Uri.encode(subject)}&title=${Uri.encode(title)}&body=${Uri.encode(body)}"
