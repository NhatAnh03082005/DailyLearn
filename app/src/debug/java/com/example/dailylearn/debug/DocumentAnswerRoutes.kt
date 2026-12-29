package com.example.dailylearn.debug

import android.net.Uri
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.FlashcardDraftInbox
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.di.provideDocumentAnswer
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.reader.presentation.DocumentAnswerScreen
import com.example.dailylearn.feature.account.reader.presentation.DocumentAnswerViewModel
import java.net.URL

internal fun documentBackendUrl(): String {
    val emulator = FirebaseEnvironment.usesEmulator
    val configured = BuildConfig.F20_BASE_URL
    val endpoint = configured.takeIf(String::isNotBlank)?.let { URL(it) }
    return when {
        emulator && endpoint == null -> "http://127.0.0.1:8083"
        emulator && endpoint?.protocol == "http" && endpoint.host in setOf("127.0.0.1", "10.0.2.2") ->
            "http://${endpoint.host}:8083"
        else -> configured
    }
}

private const val ANSWER_DRAFT = "document-answer-draft"

internal fun openDocumentAnswer(nav: NavHostController, id: String, version: Int, selected: String) {
    nav.currentBackStackEntry?.savedStateHandle?.set(ANSWER_DRAFT, selected)
    nav.navigate("account/document-answer/${Uri.encode(id)}/$version")
}

internal fun NavGraphBuilder.documentAnswerRoutes(
    account: AccountIntegration,
    nav: NavHostController,
    onBack: () -> Unit,
    flashcardInbox: FlashcardDraftInbox? = null,
    openFlashcardReview: ((String) -> Unit)? = null,
) {
    composable("account/document-answer/{id}/{version}", arguments = listOf(
        navArgument("id") { type = NavType.StringType },
        navArgument("version") { type = NavType.IntType },
    )) { entry ->
        val id = entry.arguments?.getString("id").orEmpty()
        val version = entry.arguments?.getInt("version") ?: 0
        val owner = account.ready.session
        val services = account.services
        val emulator = FirebaseEnvironment.usesEmulator
        val baseUrl = documentBackendUrl()
        if (baseUrl.isBlank() || id.isBlank() || version < 1) {
            FeatureScreen(stringResource(R.string.reader_document_ai), onBack) {
                Text(stringResource(R.string.assessment_backend_unconfigured))
            }
            return@composable
        }
        val language = if (LocalConfiguration.current.locales[0]?.language == "vi") "vi" else "en"
        val model = viewModel<DocumentAnswerViewModel> {
            fun checkScope() {
                val active = account.ready.session
                if (active.userId != owner.userId || services.firebaseAuth.currentUser?.uid != owner.userId) {
                    throw StudyDataException(ErrorCode.UNAUTHENTICATED)
                }
                if (active.workspaceId != owner.workspaceId) throw StudyDataException(ErrorCode.FORBIDDEN)
            }
            val draft = nav.previousBackStackEntry?.savedStateHandle?.remove<String>(ANSWER_DRAFT).orEmpty()
            DocumentAnswerViewModel(
                provideDocumentAnswer(baseUrl, owner.workspaceId, id, version, language, emulator,
                    token = { checkScope(); services.auth.idToken() }, checkScope = ::checkScope),
                draft,
                onReviewDrafts = if (flashcardInbox != null && openFlashcardReview != null) { batch ->
                    checkScope()
                    val batchId = flashcardInbox.submit(owner, batch)
                    checkScope()
                    openFlashcardReview(batchId)
                } else null,
            )
        }
        DocumentAnswerScreen(model, onCitation = { nav.navigate(assessmentSourceRoute(it)) }, onBack = onBack)
    }
}
