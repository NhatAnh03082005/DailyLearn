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
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.feature.account.AccountScreen
import com.example.dailylearn.feature.assessment.AssessmentScreen
import com.example.dailylearn.feature.assistant.AssistantScreen
import com.example.dailylearn.feature.flashcard.FlashcardScreen
import com.example.dailylearn.feature.knowledge.KnowledgeScreen
import com.example.dailylearn.feature.knowledge.KnowledgeTreePreviewScreen
import com.example.dailylearn.feature.knowledge.KnowledgeViewModel
import com.example.dailylearn.feature.knowledge.SummaryPreviewScreen
import com.example.dailylearn.feature.planner.StudyPlannerDatabase
import com.example.dailylearn.feature.planner.StudyPlannerScreen
import com.example.dailylearn.feature.planner.StudyPlannerViewModel

private enum class Feature(val route: String, @get:StringRes val label: Int) {
    ACCOUNT("account", R.string.feature_account),
    KNOWLEDGE("knowledge", R.string.feature_knowledge),
    FLASHCARD("flashcard", R.string.feature_flashcard),
    ASSESSMENT("assessment", R.string.feature_assessment),
    ASSISTANT("assistant", R.string.feature_assistant),
}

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
                model, SearchRequest(workspaceId, documents, fixture.searchQuery), openCitation, back,
                onOpenPlanner = { nav.navigate("study-planner") },
                onOpenSummaryPreview = { nav.navigate("summary-preview") },
                onOpenTreePreview = { nav.navigate("knowledge-tree-preview") },
            )
        }
        composable("summary-preview") {
            SummaryPreviewScreen(fixture.document.fileName, back)
        }
        composable("knowledge-tree-preview") {
            KnowledgeTreePreviewScreen(fixture.document.fileName, back)
        }
        composable("study-planner") {
            val context = LocalContext.current
            val model = viewModel {
                StudyPlannerViewModel(StudyPlannerDatabase.get(context).tasks(), fixture.session)
            }
            StudyPlannerScreen(model, back)
        }
        composable(Feature.FLASHCARD.route) {
            FlashcardScreen(fixture.flashcards, openCitation, back)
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
