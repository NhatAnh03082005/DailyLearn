package com.example.dailylearn.debug

import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.example.dailylearn.R
import com.example.dailylearn.core.data.AiGateway
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.domain.repository.FlashcardDraftInbox
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.di.AccountIntegration
import com.example.dailylearn.di.OnlineAssessment
import com.example.dailylearn.di.assessmentSourceRoute
import com.example.dailylearn.di.assessmentSourceRoutes
import com.example.dailylearn.di.solverCommunityDraftRoute
import com.example.dailylearn.feature.assessment.AssessmentScreen
import com.example.dailylearn.feature.assessment.AssessmentStorage
import com.example.dailylearn.feature.assessment.GenerationPreview
import com.example.dailylearn.feature.assessment.ImageSolvePreview
import com.example.dailylearn.feature.assessment.LearningEventSink
import com.example.dailylearn.feature.assessment.LocalQuestionBankRepository
import com.example.dailylearn.feature.assessment.LocalQuizRepository
import com.example.dailylearn.feature.assessment.MistakeReviewPreview
import com.example.dailylearn.feature.assessment.Question
import com.example.dailylearn.feature.assessment.QuestionBankScreen
import com.example.dailylearn.feature.assessment.QuestionDraft
import com.example.dailylearn.feature.assessment.QuizScreen
import com.example.dailylearn.feature.assessment.SolveEventOutbox
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun NavGraphBuilder.assessmentRoutes(
    route: String,
    fixture: SeminarFixture,
    gateway: AiGateway,
    request: SolveRequest,
    onOpenCitation: (Citation) -> Unit,
    onSaveCitation: (Citation) -> Unit,
    onBack: () -> Unit,
    eventSink: LearningEventSink? = null,
    account: AccountIntegration? = null,
    accountDocuments: () -> List<DocumentMetadata> = { emptyList() },
    flashcardInbox: FlashcardDraftInbox,
    openReview: (String) -> Unit,
    communityDraftInbox: CommunityDraftInbox? = null,
    navigate: (String) -> Unit,
) {
    val links: @Composable ColumnScope.() -> Unit = {
        listOf(
            "assessment/bank" to R.string.assessment_bank,
            "assessment/quiz" to R.string.assessment_quiz,
            "assessment/generation" to R.string.assessment_generation,
            "assessment/mistakes" to R.string.assessment_mistake_review,
            "assessment/image" to R.string.assessment_image_solve,
        ).forEach { (destination, label) ->
            TextButton(onClick = { navigate(destination) }) { Text(stringResource(label)) }
        }
        TextButton(onClick = { navigate(COMMUNITY_SAMPLE_ROUTE) }) {
            Text(stringResource(R.string.community_sample_title))
        }
    }
    val openLiveCitation: (Citation) -> Unit = { navigate(assessmentSourceRoute(it)) }
    val openCommunityDraft: (String) -> Unit = { navigate(solverCommunityDraftRoute(it)) }
    composable(route) {
        if (account != null) {
            OnlineAssessment(account, accountDocuments(), eventSink, openLiveCitation, onSaveCitation, onBack,
                flashcardInbox, openReview, communityDraftInbox, openCommunityDraft, links = links)
        } else {
            val outbox = if (eventSink != null) SolveEventOutbox(rememberAssessmentStorage(fixture.session)) else null
            AssessmentScreen(
                initialRequest = request,
                solve = gateway::solve,
                onOpenCitation = onOpenCitation,
                onBack = onBack,
                fixtureMode = true,
                userId = if (eventSink != null) fixture.session.userId else null,
                eventSink = eventSink,
                eventOutbox = outbox,
                onSaveCitation = onSaveCitation,
                assessmentLinks = links,
            )
        }
    }
    composable("assessment/bank") {
        val storage = rememberAssessmentStorage(fixture.session)
        val bank = remember(storage) { LocalQuestionBankRepository(storage) }
        QuestionBankScreen(fixture.session, bank, onBack, localStorage = true)
    }
    composable("assessment/quiz") {
        val storage = rememberAssessmentStorage(fixture.session)
        val bank = remember(storage) { LocalQuestionBankRepository(storage) }
        val quiz = remember(storage) { LocalQuizRepository(storage) }
        val topic = stringResource(R.string.assessment_calculus)
        val samples = remember(topic) {
            listOf(
                Question("sample-power-2", 1, QuestionDraft("(x²)′ = ?", topic, listOf("x", "2x", "x²", "2"), 1)),
                Question("sample-power-3", 1, QuestionDraft("(x³)′ = ?", topic, listOf("3x²", "3x", "x³", "x"), 0)),
            )
        }
        QuizScreen(fixture.session, bank, quiz, samples, onBack, eventSink = eventSink)
    }
    composable("assessment/generation") { GenerationPreview(fixture.document.fileName, onBack) }
    composable("assessment/mistakes") { MistakeReviewPreview(onBack) }
    composable("assessment/image") {
        if (account != null) {
            OnlineAssessment(account, accountDocuments(), eventSink, openLiveCitation, onSaveCitation, onBack,
                flashcardInbox, openReview, communityDraftInbox, openCommunityDraft, fromImage = true)
            return@composable
        }
        val context = LocalContext.current
        val image by produceState<ImageBitmap?>(null, fixture.ocrAsset, context) {
            value = withContext(Dispatchers.IO) {
                try {
                    context.assets.open(fixture.ocrAsset).use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                } catch (_: IOException) {
                    null
                }
            }
        }
        ImageSolvePreview(image, fixture.ocrText, onBack)
    }
    if (account != null) assessmentSourceRoutes(account, onBack)
}

@Composable
private fun rememberAssessmentStorage(owner: StudySession): AssessmentStorage {
    val directory = LocalContext.current.noBackupFilesDir
    return remember(directory, owner) { AssessmentStorage(directory, owner, seminarMode = true) }
}
