package com.example.dailylearn.debug

import android.content.Context
import android.net.Uri
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.di.provideCommunityDraftInbox
import com.example.dailylearn.di.provideCommunityPreviewPosts
import com.example.dailylearn.feature.community.presentation.CommunityComposerScreen
import com.example.dailylearn.feature.community.presentation.CommunityComposerViewModel
import com.example.dailylearn.feature.community.presentation.CommunityFeedScreen
import com.example.dailylearn.feature.community.presentation.CommunityFeedViewModel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

internal const val COMMUNITY_SAMPLE_ROUTE = "community/sample"
private const val COMPOSER_PATH = "community/compose"
private const val COMPOSER_ROUTE = "$COMPOSER_PATH/{draftId}"
private val previewProfileA = StudySession("community-c3-fixture", "A", "community-c3-fixture", "C3 sample")
private val previewProfileB = StudySession("community-preview-b", "B", "community-c3-fixture", "C3 sample")

internal class CommunityPreviewProfiles {
    var active by mutableStateOf(previewProfileA)
        private set

    fun switchProfile() {
        active = if (active == previewProfileA) previewProfileB else previewProfileA
    }
}

internal fun NavGraphBuilder.communitySampleRoutes(
    nav: NavController,
    profiles: CommunityPreviewProfiles,
    onBack: () -> Unit,
) {
    composable(COMMUNITY_SAMPLE_ROUTE) {
        val context = LocalContext.current
        val session = profiles.active
        val inbox = remember(context, profiles) { provideCommunityDraftInbox(context) { profiles.active.userId } }
        val posts = remember(context, profiles) { provideCommunityPreviewPosts(context) { profiles.active } }
        val model = viewModel(key = "community-feed:${session.userId}") { CommunityFeedViewModel(session, posts) }
        val scope = rememberCoroutineScope()
        var isLoading by remember(session) { mutableStateOf(false) }
        var error by remember(session) { mutableStateOf<ErrorCode?>(null) }
        CommunityFeedScreen(model, onNewPost = { nav.navigate(COMPOSER_PATH) }, onBack = onBack) {
            Text(stringResource(R.string.community_sample_notice))
            Text(stringResource(R.string.community_preview_profile, session.displayName))
            OutlinedButton(enabled = !isLoading, onClick = profiles::switchProfile) {
                Text(stringResource(R.string.community_switch_profile))
            }
            error?.let { StudyError(it) }
            TextButton(enabled = !isLoading, onClick = {
                isLoading = true
                error = null
                scope.launch {
                    try {
                        val sample = loadCommunitySample(context)
                        val id = inbox.get(session, sample.draftId)?.draftId ?: inbox.submit(session, sample)
                        if (profiles.active == session) {
                            nav.navigate("$COMPOSER_PATH/${Uri.encode(id)}") { launchSingleTop = true }
                        }
                    } catch (failure: StudyDataException) {
                        error = failure.code
                    } finally {
                        isLoading = false
                    }
                }
            }) { Text(stringResource(R.string.community_open_sample)) }
        }
    }
    composable(COMPOSER_PATH) { PreviewCommunityComposer(profiles, draftId = null, onBack = onBack) }
    composable(COMPOSER_ROUTE, arguments = listOf(navArgument("draftId") { type = NavType.StringType })) { entry ->
        PreviewCommunityComposer(profiles, entry.arguments?.getString("draftId").orEmpty(), onBack)
    }
}

@Composable
private fun PreviewCommunityComposer(profiles: CommunityPreviewProfiles, draftId: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val session = profiles.active
    val model = viewModel(key = "community-compose:${session.userId}") {
        CommunityComposerViewModel(
            session,
            provideCommunityDraftInbox(context) { profiles.active.userId },
            provideCommunityPreviewPosts(context) { profiles.active },
            draftId,
        )
    }
    CommunityComposerScreen(model, onBack, notice = stringResource(R.string.community_sample_notice))
}

private suspend fun loadCommunitySample(context: Context): CommunityDraft = withContext(Dispatchers.IO) {
    try {
        val json = JSONObject(context.assets.open("community-draft.example.json").bufferedReader().use { it.readText() })
        if (json.getInt("schemaVersion") != 1) throw StudyDataException(ErrorCode.INVALID_INPUT)
        CommunityDraft(
            draftId = json.getString("draftId"),
            origin = CommunityDraft.Origin.valueOf(json.getString("origin")),
            postType = CommunityDraft.PostType.valueOf(json.getString("postType")),
            body = json.getString("body"),
            createdAtMillis = json.getLong("createdAtMillis"),
            title = json.optString("title").takeIf { json.has("title") },
            subject = json.optString("subject").takeIf { json.has("subject") },
        )
    } catch (_: IOException) {
        throw StudyDataException(ErrorCode.UNAVAILABLE)
    } catch (_: JSONException) {
        throw StudyDataException(ErrorCode.INVALID_INPUT)
    } catch (_: IllegalArgumentException) {
        throw StudyDataException(ErrorCode.INVALID_INPUT)
    }
}
