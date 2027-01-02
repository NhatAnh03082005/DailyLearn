package com.example.dailylearn.di

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.R
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.domain.repository.FlashcardDraftInbox
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.reader.LibraryReaderFiles
import com.example.dailylearn.feature.account.reader.ReaderDocument
import com.example.dailylearn.feature.account.reader.ReaderScreen
import com.example.dailylearn.feature.account.reader.ReaderViewModel
import com.example.dailylearn.feature.account.reader.resolveReaderDocument
import com.example.dailylearn.feature.assessment.AuthenticatedAssessmentScreen
import com.example.dailylearn.feature.assessment.FirebaseAssessmentSession
import com.example.dailylearn.feature.assessment.LearningEventSink
import java.net.URL
import kotlinx.coroutines.CancellationException

/** Opens a cited page from the signed-in library (F-TL04, F-TL05). */
internal fun NavGraphBuilder.assessmentSourceRoutes(account: AccountIntegration, onBack: () -> Unit) {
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

internal fun assessmentSourceRoute(citation: Citation): String =
    "assessment/source/${Uri.encode(citation.documentId)}/${citation.documentVersion}/${citation.pageNumber}"

@Composable
internal fun OnlineAssessment(
    account: AccountIntegration,
    documents: List<DocumentMetadata>,
    eventSink: LearningEventSink?,
    onOpenCitation: (Citation) -> Unit,
    onSaveCitation: ((Citation) -> Unit)?,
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
