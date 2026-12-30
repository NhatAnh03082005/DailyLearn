package com.example.dailylearn.debug

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.R
import com.example.dailylearn.di.provideReaderNotes
import com.example.dailylearn.di.providePdfPageOcr
import com.example.dailylearn.core.data.AiGateway
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.feature.account.reader.LibraryReaderFiles
import com.example.dailylearn.feature.account.reader.ReaderDocument
import com.example.dailylearn.feature.account.reader.ReaderScreen
import com.example.dailylearn.feature.account.reader.ReaderViewModel
import com.example.dailylearn.feature.account.reader.resolveReaderDocument
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.assessment.AssessmentScreen
import com.example.dailylearn.feature.assessment.AssessmentStorage
import com.example.dailylearn.core.domain.repository.FlashcardDraftInbox
import com.example.dailylearn.feature.assessment.AuthenticatedAssessmentScreen
import com.example.dailylearn.feature.assessment.FirebaseAssessmentSession
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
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
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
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
    if (account != null) {
        composable("assessment/source/{document}/{version}/{page}", arguments = listOf(
            navArgument("document") { type = NavType.StringType },
            navArgument("version") { type = NavType.IntType },
            navArgument("page") { type = NavType.IntType },
        )) { entry ->
            val args = requireNotNull(entry.arguments)
            val id = args.getString("document").orEmpty()
            val version = args.getInt("version")
            val page = args.getInt("page")
            val owner = account.ready.session
            val services = account.services
            val context = LocalContext.current
            val resolved by produceState<Result<ReaderDocument>?>(null, owner, id, version) {
                value = try {
                    Result.success(resolveReaderDocument(owner, services.library, services.offline, id, version))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Result.failure(failure)
                }
            }
            val document = resolved?.getOrNull()
            if (document == null) {
                FeatureScreen(stringResource(R.string.reader_title), onBack) {
                    if (resolved == null) CircularProgressIndicator()
                    else Text(stringResource(R.string.assessment_source_unavailable))
                }
            } else {
                val model = viewModel {
                    ReaderViewModel(owner, document, LibraryReaderFiles(context, owner, services.library, services.offline),
                        services.reader, initialPage = page, pdfOcr = providePdfPageOcr())
                }
                ReaderScreen(document.fileName, model, onBack, notes = remember(context) { provideReaderNotes(context) })
            }
        }
    }
}

internal fun assessmentSourceRoute(citation: Citation): String =
    "assessment/source/${Uri.encode(citation.documentId)}/${citation.documentVersion}/${citation.pageNumber}"

@Composable
private fun OnlineAssessment(
    account: AccountIntegration,
    documents: List<DocumentMetadata>,
    eventSink: LearningEventSink?,
    onOpenCitation: (Citation) -> Unit,
    onSaveCitation: (Citation) -> Unit,
    onBack: () -> Unit,
    flashcardInbox: FlashcardDraftInbox,
    openReview: (String) -> Unit,
    communityDraftInbox: CommunityDraftInbox?,
    openCommunityDraft: (String) -> Unit,
    fromImage: Boolean = false,
    links: @Composable ColumnScope.() -> Unit = {},
) {
    val owner = account.ready.session
    val emulator = FirebaseEnvironment.usesEmulator
    val baseUrl = BuildConfig.F20_BASE_URL.ifBlank { if (emulator) "http://127.0.0.1:8082" else "" }
    if (baseUrl.isBlank()) {
        FeatureScreen(stringResource(R.string.feature_assessment), onBack) {
            Text(stringResource(R.string.assessment_backend_unconfigured))
            links()
        }
        return
    }
    val session = remember(account) {
        FirebaseAssessmentSession(
            activeSession = { account.ready.session.takeIf { it.userId == account.services.firebaseAuth.currentUser?.uid } },
            loadIdToken = { uid -> account.services.auth.idToken().takeIf { account.services.firebaseAuth.currentUser?.uid == uid } },
        )
    }
    val available = documents.filter { it.uploadStatus == UploadStatus.UPLOADED && it.mimeType == "application/pdf" }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var composerDraftId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(composerDraftId) {
        val draftId = composerDraftId ?: return@LaunchedEffect
        composerDraftId = null
        openCommunityDraft(draftId)
    }
    var question by rememberSaveable { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    val selected = available.firstOrNull { it.documentId == selectedId }
    val ocrUrl = remember(baseUrl, emulator) {
        val endpoint = URL(baseUrl)
        if (emulator && endpoint.protocol == "http" && endpoint.host in setOf("127.0.0.1", "10.0.2.2")) {
            "http://${endpoint.host}:8083"
        } else baseUrl
    }
    AuthenticatedAssessmentScreen(
        owner, listOfNotNull(selected), baseUrl, session, eventSink, onOpenCitation, onBack,
        allowEmulatorHttp = emulator, onSaveCitation = onSaveCitation,
        advancedOcrBaseUrl = ocrUrl,
        flashcardInbox = flashcardInbox, openFlashcardReview = openReview,
        fromImage = fromImage, requireIndexedSource = false,
        communityInbox = communityDraftInbox,
        openCommunityComposer = { composerDraftId = it },
        question = question, onQuestionChanged = { question = it },
        sourceInput = { busy ->
            if (available.isNotEmpty()) {
                Box {
                    OutlinedButton(onClick = { expanded = true }, enabled = !busy) {
                        Text(selected?.fileName ?: stringResource(R.string.assessment_choose_pdf))
                    }
                    DropdownMenu(expanded = expanded && !busy, onDismissRequest = { expanded = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.assessment_no_pdf)) }, onClick = {
                            selectedId = null
                            expanded = false
                        })
                        available.forEach { item ->
                            DropdownMenuItem(text = { Text(item.fileName) }, onClick = {
                                selectedId = item.documentId
                                expanded = false
                            })
                        }
                    }
                }
            }
        },
        assessmentLinks = links,
    )
}

@Composable
private fun rememberAssessmentStorage(owner: StudySession): AssessmentStorage {
    val directory = LocalContext.current.noBackupFilesDir
    return remember(directory, owner) { AssessmentStorage(directory, owner, seminarMode = true) }
}
