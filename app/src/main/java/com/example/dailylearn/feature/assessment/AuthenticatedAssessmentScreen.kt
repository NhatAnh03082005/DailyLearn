package com.example.dailylearn.feature.assessment

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.repository.CommunityDraftInbox
import com.example.dailylearn.core.domain.repository.FlashcardDraftInbox
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.di.provideFastExerciseOcr
import com.example.dailylearn.feature.assessment.data.HttpExerciseOcr

internal const val ANDROID_EMULATOR_SOLVE_BASE_URL = "http://10.0.2.2:8081"

@Composable
internal fun AuthenticatedAssessmentScreen(
    owner: StudySession,
    selectedDocuments: List<DocumentMetadata>,
    baseUrl: String,
    session: FirebaseAssessmentSession,
    eventSink: LearningEventSink?,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
    allowEmulatorHttp: Boolean = false,
    advancedOcrBaseUrl: String? = null,
    onSaveCitation: ((Citation) -> Unit)? = null,
    fromImage: Boolean = false,
    requireIndexedSource: Boolean = true,
    sourceInput: (@Composable (Boolean) -> Unit)? = null,
    question: String = "",
    onQuestionChanged: (String) -> Unit = {},
    flashcardInbox: FlashcardDraftInbox? = null,
    communityInbox: CommunityDraftInbox? = null,
    openFlashcardReview: ((String) -> Unit)? = null,
    openCommunityComposer: ((String) -> Unit)? = null,
    assessmentLinks: @Composable ColumnScope.() -> Unit = {},
) {
    require(selectedDocuments.all { it.workspaceId == owner.workspaceId })
    val latestSession by rememberUpdatedState(session)
    val latestDocuments by rememberUpdatedState(selectedDocuments)
    val latestEventSink by rememberUpdatedState(eventSink)
    val locale = LocalConfiguration.current.locales[0]?.language
    val fastOcr = remember(fromImage) { if (fromImage) provideFastExerciseOcr() else null }
    val advancedOcr = remember(owner, fromImage, advancedOcrBaseUrl, locale, allowEmulatorHttp) {
        if (fromImage && advancedOcrBaseUrl != null) {
            HttpExerciseOcr(advancedOcrBaseUrl, allowEmulatorHttp, if (locale == "vi") "vi" else "en",
                token = { latestSession.authenticate(owner)?.idToken },
                checkSession = { latestSession.checkScope(owner) })
        } else null
    }
    val repository = remember(owner, baseUrl, allowEmulatorHttp) {
        HttpSolveRepository(
            baseUrl, owner, { latestSession.authenticate(owner) }, allowEmulatorHttp,
            currentSession = { latestSession.current() },
        )
    }
    val directory = LocalContext.current.noBackupFilesDir
    val outbox = remember(directory, owner.userId, owner.workspaceId) {
        SolveEventOutbox(AssessmentStorage(directory, owner, seminarMode = false))
    }
    val scopedSink = if (eventSink == null) null else LearningEventSink { userId, event ->
        latestSession.checkScope(owner)
        val sink = latestEventSink ?: throw StudyDataException(ErrorCode.UNAVAILABLE)
        sink.publish(userId, event)
    }
    val sourceRevision = selectedDocuments.joinToString(",") {
        "${it.documentVersion}/${it.pageCount}/${it.uploadStatus}/${it.indexStatus}"
    }
    fun canUseCitation(citation: Citation): Boolean {
        val active = latestSession.current()
        return active?.userId == owner.userId && active.workspaceId == owner.workspaceId &&
            matchesSource(citation, latestDocuments, requireIndexedSource)
    }
    AssessmentScreen(
        initialRequest = SolveRequest(owner.workspaceId, selectedDocuments.map { it.documentId }, question),
        solve = { request ->
            repository.solve(request).also { solution ->
                if (!solution.citations.all { matchesSource(it, latestDocuments, requireIndexedSource) }) {
                    throw StudyDataException(ErrorCode.NOT_FOUND)
                }
            }
        },
        onOpenCitation = { citation ->
            if (canUseCitation(citation)) onOpenCitation(citation)
        },
        onBack = onBack,
        fixtureMode = false,
        userId = owner.userId,
        eventSink = scopedSink,
        eventOutbox = outbox,
        solverScope = "$baseUrl:$allowEmulatorHttp:${eventSink != null}:$sourceRevision",
        onSaveCitation = onSaveCitation?.let { save ->
            { citation -> if (canUseCitation(citation)) save(citation) }
        },
        questionInput = fastOcr?.let { local -> { busy, edit -> AssessmentImageInput(busy, edit, local, advancedOcr) } },
        sourceInput = sourceInput,
        onQuestionChanged = onQuestionChanged,
        hint = repository::hint,
        onReviewFlashcards = if (flashcardInbox != null && openFlashcardReview != null) { batch ->
            latestSession.checkScope(owner)
            val batchId = flashcardInbox.submit(owner, batch)
            latestSession.checkScope(owner)
            openFlashcardReview(batchId)
        } else null,
        onOpenCommunityDraft = if (communityInbox != null && openCommunityComposer != null) { draft ->
            latestSession.checkScope(owner)
            val draftId = communityInbox.submit(owner, draft)
            latestSession.checkScope(owner)
            openCommunityComposer(draftId)
        } else null,
        assessmentLinks = assessmentLinks,
    )
}

internal fun matchesSource(citation: Citation, documents: List<DocumentMetadata>, requireIndexed: Boolean = true): Boolean = documents.any {
    it.documentId == citation.documentId && it.documentVersion == citation.documentVersion &&
        it.uploadStatus == UploadStatus.UPLOADED && (!requireIndexed || it.indexStatus == IndexStatus.READY) &&
        citation.pageNumber in 1..it.pageCount
}
