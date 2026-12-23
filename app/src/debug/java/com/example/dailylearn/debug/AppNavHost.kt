package com.example.dailylearn.debug

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.core.data.SearchRequest
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.data.local.DailyLearnDatabase
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.LearningEvent
import com.example.dailylearn.core.model.canResolve
import com.example.dailylearn.feature.account.AccountScreen
import com.example.dailylearn.feature.assessment.LearningEventSink
import com.example.dailylearn.feature.assistant.AssistantDatabase
import com.example.dailylearn.feature.assistant.AssistantLearningEventRepository
import com.example.dailylearn.feature.community.CommunityActor
import com.example.dailylearn.feature.community.CommunityDatabase
import com.example.dailylearn.feature.community.CommunityViewModel
import com.example.dailylearn.feature.community.FirestoreCommunityRepository
import com.example.dailylearn.feature.community.LocalCommunityRepository
import com.example.dailylearn.feature.flashcard.Flashcard
import com.example.dailylearn.feature.flashcard.FlashcardAiPreviewScreen
import com.example.dailylearn.feature.flashcard.FlashcardDeck
import com.example.dailylearn.feature.flashcard.FlashcardScreen
import com.example.dailylearn.feature.flashcard.FlashcardViewModel
import com.example.dailylearn.feature.flashcard.FlashcardVoicePreviewScreen
import com.example.dailylearn.feature.flashcard.data.FlashcardPdfExporter
import com.example.dailylearn.feature.flashcard.data.FlashcardRepository
import com.example.dailylearn.feature.quiz.ApprovedQuizScreen
import com.example.dailylearn.feature.quiz.MistakeNotebookScreen
import com.example.dailylearn.feature.quiz.QuizPackDatabase
import com.example.dailylearn.feature.quiz.QuizPackRepository
import com.example.dailylearn.feature.quiz.QuizPackViewModel
import com.example.dailylearn.feature.streak.StudyStreakDatabase
import com.example.dailylearn.feature.streak.StudyStreakRepository
import com.example.dailylearn.feature.streak.StudyStreakViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.example.dailylearn.feature.knowledge.KnowledgeScreen
import com.example.dailylearn.feature.knowledge.KnowledgeTreePreviewScreen
import com.example.dailylearn.feature.knowledge.KnowledgeViewModel
import com.example.dailylearn.feature.knowledge.SummaryPreviewScreen
import com.example.dailylearn.feature.knowledge.SummaryScreen
import com.example.dailylearn.feature.knowledge.SummaryDatabase
import com.example.dailylearn.feature.knowledge.SummaryViewModel
import com.example.dailylearn.feature.knowledge.SearchHistoryDatabase
import com.example.dailylearn.feature.knowledge.KnowledgeCollectionDatabase
import com.example.dailylearn.feature.knowledge.KnowledgeCollectionScreen
import com.example.dailylearn.feature.knowledge.KnowledgeCollectionViewModel
import com.example.dailylearn.feature.knowledge.KnowledgeNoteDialog
import com.example.dailylearn.feature.knowledge.KnowledgeTreeDatabase
import com.example.dailylearn.feature.knowledge.KnowledgeTreeScreen
import com.example.dailylearn.feature.knowledge.KnowledgeTreeViewModel
import com.example.dailylearn.feature.knowledge.KnowledgeTreeMapScreen
import com.example.dailylearn.feature.knowledge.IndexManagementScreen
import com.example.dailylearn.feature.planner.StudyPlannerDatabase
import com.example.dailylearn.feature.planner.StudyPlannerScreen
import com.example.dailylearn.feature.planner.StudyPlannerViewModel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

private enum class Feature(val route: String) {
    ACCOUNT("account"),
    KNOWLEDGE("knowledge"),
    FLASHCARD("flashcard"),
    ASSESSMENT("assessment"),
    ASSISTANT(StudyTab.ASSISTANT.route),
}

private const val FLASHCARD_AI_PREVIEW_ROUTE = "flashcard/ai-preview"
private const val FLASHCARD_VOICE_PREVIEW_ROUTE = "flashcard/voice-preview"

@Composable
internal fun AppNavHost(fixture: SeminarFixture, account: AccountIntegration? = null) {
    val nav = rememberNavController()
    val gateway = remember(fixture) { FixtureGateway(fixture) }
    val repository = remember { SeminarSearchRepository() }
    val knowledgeRepository = if (BuildConfig.SEMINAR_SEARCH) repository else gateway
    val workspaceId = fixture.session.workspaceId
    val library = viewModel { SeminarLibraryViewModel(workspaceId, repository) }
    val libraryState by library.state.collectAsStateWithLifecycle()
    val accountDocuments by remember(account, fixture.session) {
        account?.services?.library?.observeDocuments(fixture.session)
            ?.map { entries -> entries.filter { !it.isDeleted && it.isReadable }.map { it.metadata } }
            ?.catch { emit(emptyList()) }
            ?: flowOf(emptyList())
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val context = LocalContext.current
    val collection = viewModel {
        KnowledgeCollectionViewModel(KnowledgeCollectionDatabase.get(context).notes(), fixture.session)
    }
    val assistantEventRepository = remember(context) {
        AssistantLearningEventRepository(AssistantDatabase.get(context).learningEvents())
    }
    val streakRepository = remember(context) {
        StudyStreakRepository(StudyStreakDatabase.get(context).studyDays())
    }
    val streakModel = viewModel {
        StudyStreakViewModel(
            session = fixture.session,
            repository = streakRepository,
            eventSources = listOf(
                DailyLearnDatabase.get(context).learningEventDao().observeEvents(fixture.session.userId, workspaceId),
                AssistantDatabase.get(context).learningEvents().observeEvents(fixture.session.userId, workspaceId)
                    // Legacy F18 quiz emits even on 0-answered submits; those are guarded via onQualifiedQuiz instead.
                    .map { events -> events.filterNot { it.featureId == "F18" && it.eventId.startsWith("f18-") } },
            ),
        )
    }
    val streakStatus by streakModel.status.collectAsStateWithLifecycle()
    val quizPackRepository = remember(context) {
        QuizPackRepository(QuizPackDatabase.get(context).quizPacks())
    }
    val flashcardRepository = remember(context) {
        FlashcardRepository(DailyLearnDatabase.get(context))
    }
    val defaultDeck = remember(fixture.session, workspaceId) {
        FlashcardDeck(fixture.session.userId, workspaceId, "demo-derivatives", "Đạo hàm")
    }
    val quizPackModel = viewModel {
        QuizPackViewModel(
            session = fixture.session,
            repository = quizPackRepository,
            loadBundledPackJson = {
                context.assets.open("packs/derivatives-v1.json").bufferedReader().use { it.readText() }
            },
            onQuizSubmitted = { attempt ->
                if (attempt.qualifiesForStudyDay) {
                    val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }.format(Date(attempt.submittedAtMillis))
                    assistantEventRepository.record(
                        fixture.session.userId,
                        LearningEvent(
                            eventId = "approved-f18-${attempt.attemptId}",
                            workspaceId = workspaceId,
                            featureId = "F18",
                            occurredAt = iso,
                            topic = attempt.topicFilter?.takeUnless { it == "retry" }
                                ?: attempt.questions.firstOrNull()?.topic
                                ?: "Đạo hàm",
                        ),
                    )
                    streakRepository.recordStudyDay(fixture.session.userId, "F18", attempt.submittedAtMillis)
                }
            },
            onCreateFlashcard = { front, back, citation ->
                flashcardRepository.initializeDeck(
                    defaultDeck,
                    fixture.flashcards.map { Flashcard(it.cardId, it.question, it.answer, it.citation) },
                )
                flashcardRepository.saveCard(
                    defaultDeck,
                    cardId = null,
                    question = front,
                    answer = back,
                    citation = citation,
                )
            },
        )
    }
    val communityActor = remember(fixture.session, account) {
        CommunityActor(
            userId = fixture.session.userId,
            displayName = fixture.session.displayName,
            isGuest = account == null,
        )
    }
    val communityRepository = remember(context, account) {
        if (account != null) FirestoreCommunityRepository(account.services.firestore)
        else LocalCommunityRepository(CommunityDatabase.get(context).community())
    }
    val communityModel = viewModel {
        CommunityViewModel(actor = communityActor, repository = communityRepository)
    }
    if (account == null) {
        LaunchedEffect(assistantEventRepository, fixture) {
            assistantEventRepository.record(fixture.session.userId, fixture.learningEvent)
        }
    }
    val sharedEventSink = remember(assistantEventRepository) {
        LearningEventSink { userId, event -> assistantEventRepository.record(userId, event) }
    }
    var replacingId by rememberSaveable { mutableStateOf<String?>(null) }
    var replacingVersion by rememberSaveable { mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val targetId = replacingId
        val version = replacingVersion
        replacingId = null
        replacingVersion = 0
        if (uri != null) {
            if (targetId == null) {
                library.upload(context, uri)
            } else {
                val document = library.state.value.documents.firstOrNull {
                    it.documentId == targetId && it.documentVersion == version
                }
                if (document == null) library.reportVersionConflict() else library.upload(context, uri, document)
            }
        }
    }
    LaunchedEffect(library) {
        if (BuildConfig.SEMINAR_SEARCH) library.refresh()
    }
    val back: () -> Unit = { nav.popBackStack() }
    fun openSource(document: DocumentMetadata, page: Int) {
        nav.navigate("source/${Uri.encode(document.documentId)}/${document.documentVersion}/$page")
    }
    val openCitation: (Citation) -> Unit = { citation ->
        when {
            (listOf(fixture.document) + libraryState.documents).any { it.canResolve(citation) } -> {
                nav.navigate("source/${Uri.encode(citation.documentId)}/${citation.documentVersion}/${citation.pageNumber}")
            }
            accountDocuments.any { it.canResolve(citation) } -> {
                nav.navigate(assessmentSourceRoute(citation))
            }
        }
    }

    val graph: NavGraphBuilder.() -> Unit = {
        composable(StudyTab.TODAY.route) {
            StudyHome(account, streakStatus) { nav.navigate(it) }
        }
        composable(StudyTab.PRACTICE.route) {
            StudyPractice(back) { nav.navigate(it) }
        }
        composable("practice/quiz") {
            ApprovedQuizScreen(
                viewModel = quizPackModel,
                onOpenCitation = openCitation,
                onOpenMistakes = { nav.navigate("practice/mistakes") },
                onAskCommunity = { subject, title, body ->
                    nav.navigate(communityComposeRoute(subject, title, body))
                },
                onBack = back,
            )
        }
        composable("practice/mistakes") {
            MistakeNotebookScreen(
                viewModel = quizPackModel,
                onRetryInQuiz = { target ->
                    quizPackModel.startMistakeRetry(target)
                    nav.navigate("practice/quiz")
                },
                onOpenCitation = openCitation,
                onAskCommunity = { subject, title, body ->
                    nav.navigate(communityComposeRoute(subject, title, body))
                },
                onBack = back,
            )
        }
        communityRoutes(
            route = StudyTab.COMMUNITY.route,
            viewModel = communityModel,
            onBack = back,
            navigate = { nav.navigate(it) },
        )
        // Seminar search index (F06) uploads; in the Firebase build it opens from the library.
        val seminarAccount: @Composable () -> Unit = {
            AccountScreen(
                session = fixture.session,
                documents = listOf(fixture.document) + libraryState.documents,
                onOpenDocument = { openSource(it, 1) },
                onBack = back,
                onUpload = if (BuildConfig.SEMINAR_SEARCH) ({
                    replacingId = null
                    replacingVersion = 0
                    picker.launch(arrayOf("application/pdf"))
                }) else null,
                onRefresh = if (BuildConfig.SEMINAR_SEARCH) library::refresh else null,
                refreshing = libraryState.refreshing,
                uploading = libraryState.uploading,
                error = libraryState.error,
                onSetIndexed = if (BuildConfig.SEMINAR_SEARCH) library::setIndexed else null,
                onReplace = if (BuildConfig.SEMINAR_SEARCH) ({ document ->
                    replacingId = document.documentId
                    replacingVersion = document.documentVersion
                    picker.launch(arrayOf("application/pdf"))
                }) else null,
            )
        }
        if (account == null) {
            composable(Feature.ACCOUNT.route) { seminarAccount() }
        } else {
            accountRoutes(
                route = Feature.ACCOUNT.route,
                account = account,
                fixture = fixture,
                nav = nav,
                onBack = back,
                onSaveSamplePage = { page ->
                    collection.startSave(Citation(fixture.document.documentId, fixture.document.documentVersion, page, "", ""))
                },
                seminarAccount = if (BuildConfig.SEMINAR_SEARCH) seminarAccount else null,
            )
        }
        composable(Feature.KNOWLEDGE.route) {
            val model = viewModel {
                KnowledgeViewModel(knowledgeRepository, SearchHistoryDatabase.get(context).history(), fixture.session)
            }
            val documents = listOf(fixture.document) + libraryState.documents
            KnowledgeScreen(
                model, SearchRequest(workspaceId, documents.map(DocumentMetadata::documentId), fixture.searchQuery),
                documents, openCitation, back,
                onOpenPlanner = { nav.navigate("study-planner") },
                onOpenSummaryPreview = { nav.navigate("summary-preview") },
                onOpenSummary = { nav.navigate("summary") },
                onOpenTreePreview = { nav.navigate("knowledge-tree-preview") },
                onOpenTree = { nav.navigate("knowledge-tree") },
                onOpenCollection = { nav.navigate("knowledge-collection") },
                onSaveCitation = collection::startSave,
                onOpenIndexManagement = if (BuildConfig.SEMINAR_SEARCH) ({ nav.navigate("index-management") }) else null,
            )
        }
        composable("index-management") {
            IndexManagementScreen(
                libraryState.documents, libraryState.refreshing || libraryState.uploading, libraryState.error,
                library::refresh, library::setIndexed, back,
            )
        }
        composable("summary-preview") {
            SummaryPreviewScreen(fixture.document.fileName, back)
        }
        composable("summary") {
            val model = viewModel {
                SummaryViewModel(repository, SummaryDatabase.get(context).summaries(), fixture.session)
            }
            SummaryScreen(
                model, listOf(fixture.document) + libraryState.documents, openCitation,
                collection::startSaveWithText, back,
            )
        }
        composable("knowledge-collection") {
            KnowledgeCollectionScreen(
                collection, listOf(fixture.document) + libraryState.documents + accountDocuments, openCitation, back,
            )
        }
        composable("knowledge-tree-preview") {
            KnowledgeTreePreviewScreen(fixture.document.fileName, back)
        }
        composable("knowledge-tree") {
            val tree = viewModel {
                KnowledgeTreeViewModel(KnowledgeTreeDatabase.get(context).topics(), fixture.session)
            }
            val collectionState by collection.state.collectAsStateWithLifecycle()
            KnowledgeTreeScreen(
                tree, listOf(fixture.document) + libraryState.documents + accountDocuments,
                openCitation, back, collectionState.notes,
            ) {
                nav.navigate("knowledge-tree-map")
            }
        }
        composable("knowledge-tree-map") { entry ->
            val parent = remember(entry) { nav.getBackStackEntry("knowledge-tree") }
            val tree = viewModel<KnowledgeTreeViewModel>(viewModelStoreOwner = parent)
            KnowledgeTreeMapScreen(tree, back)
        }
        composable("study-planner") {
            val context = LocalContext.current
            val model = viewModel {
                StudyPlannerViewModel(StudyPlannerDatabase.get(context).tasks(), fixture.session, context)
            }
            StudyPlannerScreen(model, back)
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
        val assessmentRequest = SolveRequest(workspaceId, listOf(fixture.document.documentId), fixture.solveQuestion)
        assessmentRoutes(
            Feature.ASSESSMENT.route, fixture, gateway, assessmentRequest,
            openCitation, collection::startSave, back, eventSink = sharedEventSink,
            onQualifiedQuiz = { millis -> streakRepository.recordStudyDay(fixture.session.userId, "F18", millis) },
            account = account,
            accountDocuments = { accountDocuments },
        ) {
            nav.navigate(it)
        }
        assistantRoutes(
            route = Feature.ASSISTANT.route,
            fixture = fixture,
            gateway = gateway,
            documentsProvider = { listOf(fixture.document) + libraryState.documents },
            eventRepository = assistantEventRepository,
            onOpenCitation = openCitation,
            onSaveCitation = collection::startSave,
            onBack = back,
            navigate = { nav.navigate(it) },
        )
        composable(
            "source/{documentId}/{version}/{page}",
            arguments = listOf(
                navArgument("documentId") { type = NavType.StringType },
                navArgument("version") { type = NavType.IntType },
                navArgument("page") { type = NavType.IntType },
            ),
        ) {
            val arguments = requireNotNull(it.arguments)
            val page = arguments.getInt("page")
            val documentId = arguments.getString("documentId").orEmpty()
            val version = arguments.getInt("version")
            val current = (listOf(fixture.document) + libraryState.documents).firstOrNull { item ->
                item.documentId == documentId
            }
            val metadata by produceState<Result<DocumentMetadata>?>(null, documentId, version, current, libraryState.refreshing) {
                value = null
                if (current == null && libraryState.refreshing) return@produceState
                value = runCatching {
                    when {
                        current == null || version !in 1..current.documentVersion ->
                            throw IllegalArgumentException("Source version unavailable")
                        current.documentVersion == version -> current
                        else -> repository.version(documentId, version, workspaceId)
                    }
                }
            }
            val document = metadata?.getOrNull()?.takeIf { page in 1..it.pageCount }
            SourcePreview(
                document = document,
                loading = metadata == null,
                pageNumber = page,
                onBack = back,
                onSavePage = { item, sourcePage ->
                    collection.startSave(Citation(item.documentId, item.documentVersion, sourcePage, "", ""))
                },
            ) { source, file ->
                if (source == fixture.document) {
                    context.assets.open(fixture.pdfAsset).use { input ->
                        file.outputStream().use { input.copyTo(it) }
                    }
                } else {
                    repository.download(source, file)
                }
            }
        }
    }

    val currentRoute = nav.currentBackStackEntryAsState().value?.destination?.route
    val tab = StudyTab.entries.firstOrNull { it.route == currentRoute }
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (tab != null) {
                StudyNavigation(tab) { selected ->
                    when {
                        selected == tab -> Unit
                        selected == StudyTab.TODAY -> {
                            nav.popBackStack(StudyTab.TODAY.route, inclusive = false, saveState = true)
                        }
                        else -> nav.navigate(selected.route) {
                            popUpTo(StudyTab.TODAY.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = StudyTab.TODAY.route,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            builder = graph,
        )
    }
    KnowledgeNoteDialog(collection)
}
