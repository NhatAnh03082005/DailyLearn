package com.example.dailylearn.feature.assessment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.StudySession

internal const val ANDROID_EMULATOR_SOLVE_BASE_URL = "http://10.0.2.2:8081"

@Composable
internal fun AuthenticatedAssessmentScreen(
    owner: StudySession,
    selectedDocuments: List<DocumentMetadata>,
    baseUrl: String,
    authenticatedSession: suspend () -> AuthenticatedSolveSession?,
    eventSink: LearningEventSink?,
    onOpenCitation: (Citation) -> Unit,
    onBack: () -> Unit,
    allowEmulatorHttp: Boolean = false,
) {
    require(selectedDocuments.all { it.workspaceId == owner.workspaceId })
    val repository = remember(owner, baseUrl, authenticatedSession, allowEmulatorHttp) {
        HttpSolveRepository(baseUrl, owner, authenticatedSession, allowEmulatorHttp)
    }
    AssessmentScreen(
        initialRequest = SolveRequest(owner.workspaceId, selectedDocuments.map { it.documentId }, ""),
        solve = repository::solve,
        onOpenCitation = onOpenCitation,
        onBack = onBack,
        fixtureMode = false,
        userId = owner.userId,
        eventSink = eventSink,
    )
}
