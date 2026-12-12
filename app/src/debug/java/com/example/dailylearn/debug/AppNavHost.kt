package com.example.dailylearn.debug

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ChatRequest
import com.example.dailylearn.core.data.SearchRequest
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.data.local.DailyLearnDatabase
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.feature.account.AccountScreen
import com.example.dailylearn.feature.assessment.AssessmentScreen
import com.example.dailylearn.feature.assistant.AssistantScreen
import com.example.dailylearn.feature.flashcard.Flashcard
import com.example.dailylearn.feature.flashcard.FlashcardAiPreviewScreen
import com.example.dailylearn.feature.flashcard.FlashcardDeck
import com.example.dailylearn.feature.flashcard.FlashcardScreen
import com.example.dailylearn.feature.flashcard.FlashcardViewModel
import com.example.dailylearn.feature.flashcard.FlashcardVoicePreviewScreen
import com.example.dailylearn.feature.flashcard.data.FlashcardPdfExporter
import com.example.dailylearn.feature.flashcard.data.FlashcardRepository
import com.example.dailylearn.feature.knowledge.KnowledgeScreen
import com.example.dailylearn.feature.knowledge.KnowledgeViewModel

private enum class Feature(val route: String, @get:StringRes val label: Int) {
    ACCOUNT("account", R.string.feature_account),
    KNOWLEDGE("knowledge", R.string.feature_knowledge),
    FLASHCARD("flashcard", R.string.feature_flashcard),
    ASSESSMENT("assessment", R.string.feature_assessment),
    ASSISTANT("assistant", R.string.feature_assistant),
}

private const val FLASHCARD_AI_PREVIEW_ROUTE = "flashcard/ai-preview"
private const val FLASHCARD_VOICE_PREVIEW_ROUTE = "flashcard/voice-preview"

@Composable
internal fun AppNavHost(fixture: SeminarFixture) {
    val nav = rememberNavController()
    val gateway = remember(fixture) { FixtureGateway(fixture) }
    val workspaceId = fixture.session.workspaceId
    val documents = listOf(fixture.document.documentId)
    val back: () -> Unit = { nav.popBackStack() }
    val openCitation: (Citation) -> Unit = { citation ->
        if (citation.documentId == fixture.document.documentId &&
            citation.documentVersion == fixture.document.documentVersion &&
            citation.pageNumber in 1..fixture.document.pageCount
        ) {
            nav.navigate("source/${citation.pageNumber}")
        }
    }

    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            FeatureScreen(stringResource(R.string.app_name)) {
                Text(stringResource(R.string.fixture_mode), style = MaterialTheme.typography.titleMedium)
                Feature.entries.forEach { item ->
                    ElevatedCard(
                        onClick = { nav.navigate(item.route) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(item.label),
                            modifier = Modifier.padding(18.dp),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
        composable(Feature.ACCOUNT.route) {
            AccountScreen(fixture.session, fixture.document, { nav.navigate("source/1") }, back)
        }
        composable(Feature.KNOWLEDGE.route) {
            val model = viewModel { KnowledgeViewModel(gateway) }
            KnowledgeScreen(
                model, SearchRequest(workspaceId, documents, fixture.searchQuery), openCitation, back
            )
        }
        composable(Feature.FLASHCARD.route) {
            val context = LocalContext.current.applicationContext
            val model = viewModel {
                FlashcardViewModel(
                    repository = FlashcardRepository(DailyLearnDatabase.get(context)),
                    pdfExporter = FlashcardPdfExporter(context.contentResolver),
                    deck = FlashcardDeck(fixture.session.userId, workspaceId, "demo-derivatives", "Đạo hàm"),
                    sampleCards = fixture.flashcards.map {
                        Flashcard(it.cardId, it.question, it.answer, it.citation)
                    },
                )
            }
            FlashcardScreen(
                model = model,
                onOpenCitation = openCitation,
                onOpenAiPreview = { nav.navigate(FLASHCARD_AI_PREVIEW_ROUTE) },
                onOpenVoicePreview = { nav.navigate(FLASHCARD_VOICE_PREVIEW_ROUTE) },
                onBack = back,
            )
        }
        composable(FLASHCARD_AI_PREVIEW_ROUTE) {
            FlashcardAiPreviewScreen(fixture.document.fileName, fixture.flashcards, back)
        }
        composable(FLASHCARD_VOICE_PREVIEW_ROUTE) {
            FlashcardVoicePreviewScreen(fixture.flashcards.firstOrNull(), back)
        }
        composable(Feature.ASSESSMENT.route) {
            AssessmentScreen(
                gateway, SolveRequest(workspaceId, documents, fixture.solveQuestion), openCitation, back
            )
        }
        composable(Feature.ASSISTANT.route) {
            AssistantScreen(
                gateway, ChatRequest(workspaceId, documents, fixture.chatMessage), openCitation, back
            )
        }
        composable("source/{page}", arguments = listOf(navArgument("page") { type = NavType.IntType })) {
            val page = requireNotNull(it.arguments).getInt("page")
            SourcePreview(fixture.pdfAsset, page, back)
        }
    }
}
