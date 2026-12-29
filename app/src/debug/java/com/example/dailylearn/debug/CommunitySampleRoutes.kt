package com.example.dailylearn.debug

import android.content.Context
import android.net.Uri
import androidx.compose.material3.Button
import androidx.compose.material3.Text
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
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.di.provideCommunityDraftInbox
import com.example.dailylearn.feature.community.presentation.CommunityComposerScreen
import com.example.dailylearn.feature.community.presentation.CommunityComposerViewModel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

internal const val COMMUNITY_SAMPLE_ROUTE = "community/sample"
private const val COMPOSER_PATH = "community/compose"
private const val COMPOSER_ROUTE = "$COMPOSER_PATH/{draftId}"
private val sampleSession = StudySession("community-c3-fixture", "C3 sample", "community-c3-fixture", "C3 sample")

internal fun NavGraphBuilder.communitySampleRoutes(
    nav: NavController,
    samplePosts: MutableMap<String, CommunityDraft>,
    onBack: () -> Unit,
) {
    composable(COMMUNITY_SAMPLE_ROUTE) {
        val context = LocalContext.current
        val inbox = remember(context) { provideCommunityDraftInbox(context) { sampleSession.userId } }
        val scope = rememberCoroutineScope()
        var isLoading by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<ErrorCode?>(null) }
        FeatureScreen(stringResource(R.string.community_sample_title), onBack) {
            Text(stringResource(R.string.community_sample_notice))
            Text(stringResource(R.string.community_sample_count, samplePosts.size))
            samplePosts.values.forEach { Text(it.body) }
            error?.let { StudyError(it) }
            Button(enabled = !isLoading, onClick = {
                isLoading = true
                error = null
                scope.launch {
                    try {
                        val sample = loadCommunitySample(context)
                        val id = inbox.get(sampleSession, sample.draftId)?.draftId ?: inbox.submit(sampleSession, sample)
                        nav.navigate("$COMPOSER_PATH/${Uri.encode(id)}") { launchSingleTop = true }
                    } catch (failure: StudyDataException) {
                        error = failure.code
                    } finally {
                        isLoading = false
                    }
                }
            }) { Text(stringResource(R.string.community_open_sample)) }
        }
    }
    composable(COMPOSER_ROUTE, arguments = listOf(navArgument("draftId") { type = NavType.StringType })) { entry ->
        val draftId = entry.arguments?.getString("draftId").orEmpty()
        val context = LocalContext.current
        val model = viewModel {
            CommunityComposerViewModel(sampleSession, draftId, provideCommunityDraftInbox(context) { sampleSession.userId }) {
                _, draft -> samplePosts[draft.draftId] = draft
            }
        }
        CommunityComposerScreen(model, onBack, notice = stringResource(R.string.community_sample_notice))
    }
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
