package com.example.dailylearn.debug

import android.graphics.BitmapFactory
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import com.example.dailylearn.feature.assessment.AssessmentStorage
import com.example.dailylearn.feature.assessment.GenerationPreview
import com.example.dailylearn.feature.assessment.ImageSolvePreview
import com.example.dailylearn.feature.assessment.LocalQuestionBankRepository
import com.example.dailylearn.feature.assessment.LocalQuizRepository
import com.example.dailylearn.feature.assessment.MistakeReviewPreview
import com.example.dailylearn.feature.assessment.Question
import com.example.dailylearn.feature.assessment.QuestionDraft
import com.example.dailylearn.feature.assessment.QuestionBankScreen
import com.example.dailylearn.feature.assessment.QuizScreen
import com.example.dailylearn.feature.assistant.AssistantScreen
import com.example.dailylearn.feature.flashcard.FlashcardScreen
import com.example.dailylearn.feature.knowledge.KnowledgeScreen
import com.example.dailylearn.feature.knowledge.KnowledgeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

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
    val context = LocalContext.current
    val assessmentStorage = remember(context, fixture.session) {
        AssessmentStorage(context.noBackupFilesDir, fixture.session, seminarMode = true)
    }
    val questionBank = remember(assessmentStorage) { LocalQuestionBankRepository(assessmentStorage) }
    val quiz = remember(assessmentStorage) { LocalQuizRepository(assessmentStorage) }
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
            FlashcardScreen(fixture.flashcards, openCitation, back)
        }
        composable(Feature.ASSESSMENT.route) {
            AssessmentScreen(
                initialRequest = SolveRequest(workspaceId, documents, fixture.solveQuestion),
                solve = gateway::solve,
                onOpenCitation = openCitation,
                onBack = back,
                fixtureMode = true,
            ) {
                TextButton(onClick = { nav.navigate("assessment/bank") }) {
                    Text(stringResource(R.string.assessment_bank))
                }
                TextButton(onClick = { nav.navigate("assessment/quiz") }) {
                    Text(stringResource(R.string.assessment_quiz))
                }
                TextButton(onClick = { nav.navigate("assessment/generation") }) {
                    Text(stringResource(R.string.assessment_generation))
                }
                TextButton(onClick = { nav.navigate("assessment/mistakes") }) {
                    Text(stringResource(R.string.assessment_mistake_review))
                }
                TextButton(onClick = { nav.navigate("assessment/image") }) {
                    Text(stringResource(R.string.assessment_image_solve))
                }
            }
        }
        composable("assessment/bank") {
            QuestionBankScreen(fixture.session, questionBank, back, localStorage = true)
        }
        composable("assessment/quiz") {
            val topic = stringResource(R.string.assessment_calculus)
            val sampleQuestions = remember(topic) {
                listOf(
                    Question("sample-power-2", 1, QuestionDraft("(x²)′ = ?", topic, listOf("x", "2x", "x²", "2"), 1)),
                    Question("sample-power-3", 1, QuestionDraft("(x³)′ = ?", topic, listOf("3x²", "3x", "x³", "x"), 0)),
                )
            }
            QuizScreen(fixture.session, questionBank, quiz, sampleQuestions, back)
        }
        composable("assessment/generation") { GenerationPreview(fixture.document.fileName, back) }
        composable("assessment/mistakes") { MistakeReviewPreview(back) }
        composable("assessment/image") {
            val image by produceState<ImageBitmap?>(null, fixture.ocrAsset, context) {
                value = withContext(Dispatchers.IO) {
                    try {
                        context.assets.open(fixture.ocrAsset).use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                    } catch (_: IOException) {
                        null
                    }
                }
            }
            ImageSolvePreview(image, fixture.ocrText, back)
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
