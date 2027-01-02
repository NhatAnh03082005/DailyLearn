package com.example.dailylearn.debug

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.R
import com.example.dailylearn.core.data.SearchRequest
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.data.local.DailyLearnDatabase
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.di.PracticeHost
import com.example.dailylearn.di.COMMUNITY_TERMS_ROUTE
import com.example.dailylearn.di.CommunityDecks
import com.example.dailylearn.di.authenticatedCommunityRoutes
import com.example.dailylearn.di.communityShareRoute
import com.example.dailylearn.feature.account.auth.AuthError
import com.example.dailylearn.feature.account.auth.AuthException
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.community.data.HttpCommunityBoard
import com.example.dailylearn.di.recordPractice
import com.example.dailylearn.feature.flashcard.data.deckStore
import com.example.dailylearn.di.StudyJourneyModule
import com.example.dailylearn.di.FlameReminderModule
import com.example.dailylearn.di.GroupChatModule
import com.example.dailylearn.feature.groupchat.presentation.ConversationListScreen
import com.example.dailylearn.feature.groupchat.presentation.ConversationListViewModel
import com.example.dailylearn.feature.groupchat.presentation.ChatRoomScreen
import com.example.dailylearn.feature.groupchat.presentation.ChatRoomViewModel
import com.example.dailylearn.feature.journey.presentation.FlameReminderScreen
import com.example.dailylearn.feature.journey.presentation.FlameReminderViewModel
import com.example.dailylearn.feature.journey.presentation.StudyCalendarViewModel
import com.example.dailylearn.feature.journey.presentation.StudyCalendarScreen
import com.example.dailylearn.feature.journey.presentation.StudyDayDetailScreen
import com.example.dailylearn.feature.journey.presentation.StarJourneyScreen
import com.example.dailylearn.feature.journey.presentation.StarJourneyViewModel
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.canResolve
import com.example.dailylearn.di.provideCommunityDraftInbox
import com.example.dailylearn.di.provideCommunityPreviewPosts
import com.example.dailylearn.feature.account.AccountScreen
import com.example.dailylearn.feature.assessment.LearningEventSink
import com.example.dailylearn.feature.assistant.AssistantDatabase
import com.example.dailylearn.feature.assistant.AssistantLearningEventRepository
import com.example.dailylearn.feature.flashcard.Flashcard
import com.example.dailylearn.feature.flashcard.FlashcardAiPreviewScreen
import com.example.dailylearn.feature.flashcard.FlashcardDeck
import com.example.dailylearn.feature.flashcard.FlashcardScreen
import com.example.dailylearn.feature.flashcard.FlashcardViewModel
import com.example.dailylearn.feature.flashcard.FlashcardVoicePreviewScreen
import com.example.dailylearn.feature.flashcard.data.FlashcardPdfExporter
import com.example.dailylearn.feature.flashcard.data.FlashcardRepository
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Feature(val route: String) {
    ACCOUNT(StudyTab.FILES.route),
    KNOWLEDGE("knowledge"),
    FLASHCARD("flashcard"),
    ASSESSMENT("assessment"),
    ASSISTANT(StudyTab.ASSISTANT.route),
}

private const val FLASHCARD_AI_PREVIEW_ROUTE = "flashcard/ai-preview"
private const val FLASHCARD_VOICE_PREVIEW_ROUTE = "flashcard/voice-preview"

private class JourneyProfileHolder(initialUserId: String?) : ViewModel() {
    val activeProfile = MutableStateFlow(initialUserId)
}

@Composable
internal fun AppNavHost(fixture: SeminarFixture, account: AccountIntegration? = null,
    openPractice: Boolean = false, onPracticeOpened: () -> Unit = {}) {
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
    val communityPreviewProfiles = remember { CommunityPreviewProfiles() }
    val communityInbox = remember(context, communityPreviewProfiles) {
        provideCommunityDraftInbox(context) { communityPreviewProfiles.active.userId }
    }
    val communityPreviewPosts = remember(context, communityPreviewProfiles) {
        provideCommunityPreviewPosts(context) { communityPreviewProfiles.active }
    }
    val decks = remember(context) { deckStore(context) }
    val openReview: (String) -> Unit = { id -> nav.navigate("training/decks?batch=${Uri.encode(id)}") }
    val profileHolder = viewModel<JourneyProfileHolder>(key = "journey-profile-${fixture.session.userId}") {
        JourneyProfileHolder(if (account == null) fixture.session.userId else account.services.firebaseAuth.currentUser?.uid)
    }
    val activeProfile = profileHolder.activeProfile
    LaunchedEffect(context, activeProfile) {
        activeProfile.collect { id -> withContext(Dispatchers.IO) { FlameReminderModule.activate(context, id) } }
    }
    DisposableEffect(account, activeProfile) {
        val auth = account?.services?.firebaseAuth
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { current ->
            activeProfile.value = current.currentUser?.uid
        }
        auth?.addAuthStateListener(listener)
        onDispose {
            auth?.removeAuthStateListener(listener)
        }
    }
    val currentProfile by activeProfile.collectAsStateWithLifecycle()
    LaunchedEffect(fixture.session, currentProfile) {
        recordPractice(context, fixture.session, decks) { activeProfile.value }
    }
    val journey = remember(context, fixture.session.userId, activeProfile) {
        StudyJourneyModule.journey(context, fixture.session.userId, activeProfile)
    }
    val calendarModel = viewModel<StudyCalendarViewModel>(key = "calendar-${fixture.session.userId}") {
        StudyCalendarViewModel(journey)
    }
    val starModel = viewModel<StarJourneyViewModel>(key = "stars-${fixture.session.userId}") {
        StarJourneyViewModel(journey)
    }
    val reminderModel = viewModel<FlameReminderViewModel>(key = "reminder-${fixture.session.userId}") {
        FlameReminderViewModel(FlameReminderModule.settings(context, fixture.session.userId, activeProfile))
    }
    val communityDraftInbox = remember(context, account) {
        account?.let { signedIn ->
            provideCommunityDraftInbox(context) {
                signedIn.services.firebaseAuth.currentUser?.takeUnless { it.isAnonymous }?.uid
            }
        }
    }
    val communityBoard = remember(account, fixture.session) {
        account?.let { signedIn ->
            val session = fixture.session
            HttpCommunityBoard(documentBackendUrl(), FirebaseEnvironment.usesEmulator, session) {
                fun checkSession() {
                    val user = signedIn.services.firebaseAuth.currentUser
                    if (user == null || user.isAnonymous || user.uid != session.userId) {
                        throw StudyDataException(ErrorCode.UNAUTHENTICATED)
                    }
                    if (signedIn.ready.session.workspaceId != session.workspaceId) {
                        throw StudyDataException(ErrorCode.FORBIDDEN)
                    }
                }
                checkSession()
                val token = try {
                    signedIn.services.auth.idToken() ?: throw StudyDataException(ErrorCode.UNAUTHENTICATED)
                } catch (failure: AuthException) {
                    throw StudyDataException(when (failure.error) {
                        AuthError.SESSION_EXPIRED, AuthError.USER_DISABLED -> ErrorCode.UNAUTHENTICATED
                        AuthError.OFFLINE -> ErrorCode.OFFLINE
                        AuthError.TOO_MANY_REQUESTS -> ErrorCode.QUOTA_EXCEEDED
                        else -> ErrorCode.UNAVAILABLE
                    })
                }
                checkSession()
                token
            }
        }
    }
    val collection = viewModel {
        KnowledgeCollectionViewModel(KnowledgeCollectionDatabase.get(context).notes(), fixture.session)
    }
    val assistantEventRepository = remember(context) {
        AssistantLearningEventRepository(AssistantDatabase.get(context).learningEvents())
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
    LaunchedEffect(openPractice) {
        if (openPractice) {
            nav.navigate(StudyTab.PRACTICE.route) { launchSingleTop = true }
            onPracticeOpened()
        }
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
            val calendarState by calendarModel.state.collectAsStateWithLifecycle()
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            DisposableEffect(lifecycle, calendarModel) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) calendarModel.refreshToday()
                }
                lifecycle.addObserver(observer)
                onDispose { lifecycle.removeObserver(observer) }
            }
            StudyHome(account, calendarState) { nav.navigate(it) }
        }
        composable(StudyTab.PRACTICE.route) {
            StudyPractice(back) { nav.navigate(it) }
        }
        composable("training/{section}?batch={batch}", arguments = listOf(
            navArgument("batch") { type = NavType.StringType; nullable = true; defaultValue = null },
        )) { entry ->
            val owner = fixture.session
            PracticeHost(
                owner, decks, start = requireNotNull(entry.arguments?.getString("section")),
                batchId = entry.arguments?.getString("batch"),
                documents = accountDocuments,
                baseUrl = account?.let { documentBackendUrl().ifBlank { null } },
                token = {
                    fun checkOwner() {
                        if (account?.services?.firebaseAuth?.currentUser?.uid != owner.userId) {
                            throw StudyDataException(ErrorCode.UNAUTHENTICATED)
                        }
                        if (account.ready.session.workspaceId != owner.workspaceId) {
                            throw StudyDataException(ErrorCode.FORBIDDEN)
                        }
                    }
                    checkOwner()
                    val token = account?.services?.auth?.idToken() ?: throw StudyDataException(ErrorCode.UNAUTHENTICATED)
                    checkOwner()
                    token
                },
                community = communityDraftInbox,
                onShareDeck = communityBoard?.let { { id -> nav.navigate(communityShareRoute(id)) } },
                openComposer = { nav.navigate(solverCommunityDraftRoute(it)) },
                onCitation = openCitation, onExit = back,
            )
        }
        composable("journey/calendar") {
            StudyCalendarScreen(calendarModel, back) { date -> nav.navigate("journey/day/$date") }
        }
        composable("journey/stars") {
            StarJourneyScreen(starModel, back) {
                nav.navigate(StudyTab.PRACTICE.route) { popUpTo(StudyTab.TODAY.route) }
            }
        }
        composable("journey/reminder") { FlameReminderScreen(reminderModel, back) }
        if (account != null) {
            composable("group-chat") {
                val chat = remember(fixture.session.userId, fixture.session.workspaceId) {
                    GroupChatModule.create(context, fixture.session.userId, fixture.session.workspaceId)
                }
                val model = viewModel<ConversationListViewModel> { ConversationListViewModel(chat) }
                ConversationListScreen(model, back) { id -> nav.navigate("group-chat/${Uri.encode(id)}") }
            }
        }
        if (account != null) {
            composable("group-chat/{id}") { entry ->
                val id = entry.arguments?.getString("id") ?: return@composable
                val chat = remember(fixture.session.userId, fixture.session.workspaceId) {
                    GroupChatModule.create(context, fixture.session.userId, fixture.session.workspaceId)
                }
                val files = remember(chat, fixture.session) { GroupChatModule.files(context, fixture.session, chat) }
                val model = viewModel<ChatRoomViewModel> { ChatRoomViewModel(chat, id, files) }
                ChatRoomScreen(model, back)
            }
        }
        composable("journey/day/{date}") { entry ->
            val date = entry.arguments?.getString("date") ?: return@composable
            StudyDayDetailScreen(calendarModel, date, back) {
                nav.navigate(StudyTab.PRACTICE.route) { popUpTo(StudyTab.TODAY.route) }
            }
        }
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
            documentAnswerRoutes(account, nav, back, decks, openReview)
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
            openCitation, collection::startSave, back, eventSink = sharedEventSink, account = account,
            accountDocuments = { accountDocuments },
            flashcardInbox = decks, openReview = openReview,
            communityDraftInbox = communityDraftInbox,
        ) {
            nav.navigate(it)
        }
        communitySampleRoutes(nav, communityPreviewProfiles, communityInbox, communityPreviewPosts, back)
        communityComposerRoutes(communityInbox, communityPreviewPosts, { communityPreviewProfiles.active }, back) {
            stringResource(R.string.community_sample_notice)
        }
        if (account != null && communityDraftInbox != null) {
            solverCommunityDraftRoutes(account.ready.session, communityDraftInbox, posts = communityBoard,
                onTerms = { nav.navigate(COMMUNITY_TERMS_ROUTE) }, onBack = back)
            if (communityBoard != null) {
                authenticatedCommunityRoutes(
                    account.ready.session, communityDraftInbox, communityBoard,
                    CommunityDecks(decks, account.ready.session),
                    navigate = { nav.navigate(it) }, onBack = back,
                    onPractice = { nav.navigate("training/decks") },
                )
            }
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
