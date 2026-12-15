package com.example.dailylearn.debug

import android.net.Uri
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.core.data.AiGateway
import com.example.dailylearn.core.data.ChatEvent
import com.example.dailylearn.core.data.ChatRequest
import com.example.dailylearn.core.data.CombinedLearningEventRepository
import com.example.dailylearn.core.data.LearningEventRepository
import com.example.dailylearn.core.data.local.DailyLearnDatabase
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.feature.assistant.AssistantDatabase
import com.example.dailylearn.feature.assistant.AssistantLearningEventRepository
import com.example.dailylearn.feature.assistant.AssistantProfileViewModel
import com.example.dailylearn.feature.assistant.AssistantProfilesScreen
import com.example.dailylearn.feature.assistant.AssistantScreen
import com.example.dailylearn.feature.assistant.AssistantTestVersionScreen
import com.example.dailylearn.feature.assistant.ChatViewModel
import com.example.dailylearn.feature.assistant.DeviceSessionPreviewScreen
import com.example.dailylearn.feature.assistant.HttpChatRepository
import com.example.dailylearn.feature.assistant.ProgressScreen
import com.example.dailylearn.feature.assistant.ProgressViewModel
import com.example.dailylearn.feature.assistant.QuotaPreviewScreen
import com.example.dailylearn.feature.planner.PlannerLearningEventRepository
import com.example.dailylearn.feature.planner.StudyPlannerDatabase
import kotlinx.coroutines.flow.Flow

internal fun NavGraphBuilder.assistantRoutes(
    route: String,
    fixture: SeminarFixture,
    gateway: AiGateway,
    documentsProvider: () -> List<DocumentMetadata>,
    eventRepository: AssistantLearningEventRepository,
    onOpenCitation: (Citation) -> Unit,
    onSaveCitation: (Citation) -> Unit,
    onBack: () -> Unit,
    navigate: (String) -> Unit,
) {
    composable(route) {
        val context = LocalContext.current
        val database = remember(context) { AssistantDatabase.get(context) }
        val chatStream: (ChatRequest) -> Flow<ChatEvent> = remember(gateway) {
            if (BuildConfig.SEMINAR_SEARCH) {
                HttpChatRepository("http://127.0.0.1:8081", allowLocalHttp = true)::chat
            } else {
                gateway::chat
            }
        }
        val docs = documentsProvider().map(DocumentMetadata::documentId)
        val initialRequest = ChatRequest(fixture.session.workspaceId, docs, fixture.chatMessage)
        val model = viewModel {
            ChatViewModel(
                session = fixture.session,
                chatStream = chatStream,
                initialRequest = initialRequest,
                chatDao = database.chatHistory(),
                profileDao = database.profiles(),
                recordEvent = { event -> eventRepository.record(fixture.session.userId, event) },
            )
        }
        AssistantScreen(
            viewModel = model,
            fixtureMode = !BuildConfig.SEMINAR_SEARCH,
            onOpenCitation = onOpenCitation,
            onSaveCitation = onSaveCitation,
            onOpenProfiles = { navigate("assistant/profiles") },
            onOpenProgress = { navigate("assistant/progress") },
            onOpenQuotaPreview = { navigate("assistant/quota-preview") },
            onOpenDevicesPreview = { navigate("assistant/devices-preview") },
            onBack = onBack,
        )
    }

    composable("assistant/profiles") {
        val context = LocalContext.current
        val database = remember(context) { AssistantDatabase.get(context) }
        val chatStream: (ChatRequest) -> Flow<ChatEvent> = remember(gateway) {
            if (BuildConfig.SEMINAR_SEARCH) {
                HttpChatRepository("http://127.0.0.1:8081", allowLocalHttp = true)::chat
            } else {
                gateway::chat
            }
        }
        val documents = documentsProvider()
        val model = viewModel {
            AssistantProfileViewModel(
                session = fixture.session,
                profileDao = database.profiles(),
                chatStream = chatStream,
                defaultTestMessage = fixture.chatMessage,
                defaultDocumentIds = documents.map(DocumentMetadata::documentId),
            )
        }
        AssistantProfilesScreen(
            viewModel = model,
            documents = documents,
            onInspectProfile = { id -> navigate("assistant/profile-test/${Uri.encode(id)}") },
            onBack = onBack,
        )
    }

    composable(
        "assistant/profile-test/{profileId}",
        arguments = listOf(navArgument("profileId") { type = NavType.StringType }),
    ) { entry ->
        val profileId = requireNotNull(entry.arguments).getString("profileId").orEmpty()
        val context = LocalContext.current
        val database = remember(context) { AssistantDatabase.get(context) }
        val chatStream: (ChatRequest) -> Flow<ChatEvent> = remember(gateway) {
            if (BuildConfig.SEMINAR_SEARCH) {
                HttpChatRepository("http://127.0.0.1:8081", allowLocalHttp = true)::chat
            } else {
                gateway::chat
            }
        }
        val model = viewModel {
            AssistantProfileViewModel(
                session = fixture.session,
                profileDao = database.profiles(),
                chatStream = chatStream,
                defaultTestMessage = fixture.chatMessage,
                defaultDocumentIds = documentsProvider().map(DocumentMetadata::documentId),
            )
        }
        AssistantTestVersionScreen(
            profileId = profileId,
            viewModel = model,
            onOpenCitation = onOpenCitation,
            onBack = onBack,
        )
    }

    composable("assistant/progress") {
        val context = LocalContext.current
        val studyEvents = remember(context, fixture.session) {
            CombinedLearningEventRepository(
                reviews = LearningEventRepository(DailyLearnDatabase.get(context).learningEventDao()),
                planner = PlannerLearningEventRepository(StudyPlannerDatabase.get(context).tasks()),
            ).observeEvents(fixture.session)
        }
        val model = viewModel {
            ProgressViewModel(
                session = fixture.session,
                repository = eventRepository,
                externalSources = listOf(studyEvents),
            )
        }
        ProgressScreen(
            viewModel = model,
            sampleReviewTopic = fixture.learningEvent.topic,
            onBack = onBack,
        )
    }

    composable("assistant/quota-preview") {
        QuotaPreviewScreen(quota = fixture.quota, onBack = onBack)
    }

    composable("assistant/devices-preview") {
        DeviceSessionPreviewScreen(currentDevice = fixture.deviceSession, onBack = onBack)
    }
}
