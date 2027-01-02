package com.example.dailylearn.di

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.dailylearn.R
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.ProfileKind
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyGlyph
import com.example.dailylearn.core.ui.StudyIcon
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.core.ui.StudySection
import com.example.dailylearn.feature.account.data.AccountDatabase
import com.example.dailylearn.feature.account.reader.ReaderStore
import com.example.dailylearn.feature.account.sync.presentation.SyncPanel
import com.example.dailylearn.feature.account.sync.presentation.SyncViewModel
import com.example.dailylearn.feature.flashcard.data.deckStore
import com.example.dailylearn.feature.groupchat.presentation.ChatRoomScreen
import com.example.dailylearn.feature.groupchat.presentation.ChatRoomViewModel
import com.example.dailylearn.feature.groupchat.presentation.ConversationListScreen
import com.example.dailylearn.feature.groupchat.presentation.ConversationListViewModel
import com.example.dailylearn.feature.journey.presentation.CalendarUiState
import com.example.dailylearn.feature.journey.presentation.FlameReminderScreen
import com.example.dailylearn.feature.journey.presentation.FlameReminderViewModel
import com.example.dailylearn.feature.journey.presentation.StarJourneyScreen
import com.example.dailylearn.feature.journey.presentation.StarJourneyViewModel
import com.example.dailylearn.feature.journey.presentation.StudyCalendarScreen
import com.example.dailylearn.feature.journey.presentation.StudyCalendarViewModel
import com.example.dailylearn.feature.journey.presentation.StudyDayDetailScreen
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Bottom tabs. Route names and the Community tab stay provisional until P08 is decided. */
internal enum class AppTab(val route: String, @get:StringRes val label: Int, val icon: StudyGlyph) {
    HOME("home", R.string.nav_today, StudyGlyph.TODAY),
    ASSISTANT("account", R.string.nav_study_assistant, StudyGlyph.BOOK),
    PRACTICE("practice", R.string.nav_practice, StudyGlyph.CARDS),
}

private const val SOLVER = "assessment"
private const val SOLVER_IMAGE = "assessment/image"
private const val GROUP_CHAT = "group-chat"

private val sampleDocument = SampleDocument(
    DocumentMetadata(
        documentId = "calculus-derivatives", workspaceId = "", documentVersion = 1, fileName = "derivatives.pdf",
        mimeType = "application/pdf", storagePath = "", pageCount = 2,
        uploadStatus = UploadStatus.UPLOADED, indexStatus = IndexStatus.PENDING,
    ),
    asset = "sample/derivatives.pdf",
)

private val solve = StudyDestination(SOLVER, R.string.feature_assessment, R.string.home_solve_description, StudyGlyph.CHECK)
private val solveImage = StudyDestination(SOLVER_IMAGE, R.string.assessment_image_solve, R.string.home_solve_image_description, StudyGlyph.SEARCH)
private val groupChat = StudyDestination(GROUP_CHAT, R.string.groupchat_title, R.string.groupchat_home_description, StudyGlyph.PROFILE)
private val calendar = StudyDestination("journey/calendar", R.string.journey_calendar_title, R.string.journey_home_description, StudyGlyph.PLAN)
private val stars = StudyDestination("journey/stars", R.string.star_title, R.string.star_home_description, StudyGlyph.SPARK)
private val reminder = StudyDestination("journey/reminder", R.string.flame_title, R.string.flame_home_description, StudyGlyph.PLAN)
private val practiceDestinations = listOf(
    StudyDestination("training/$DECKS", R.string.practice_decks, R.string.practice_deck_hint, StudyGlyph.CARDS),
    StudyDestination("training/$EXAMS", R.string.practice_exams, R.string.practice_exam_hint, StudyGlyph.CHECK),
    StudyDestination("training/$HISTORY", R.string.practice_history, R.string.practice_history_hint, StudyGlyph.SAVED),
)

/**
 * The app for one profile. [account] is null for guests, who only get features that work on the device.
 * [onSignIn] is null when this build has no Firebase project to sign in to.
 */
@Composable
internal fun AppNavigation(
    session: StudySession,
    account: AccountIntegration?,
    onSignIn: (() -> Unit)?,
    openPractice: Boolean = false,
    onPracticeOpened: () -> Unit = {},
) {
    require((account == null) == (session.profileKind == ProfileKind.GUEST))
    val nav = rememberNavController()
    val context = LocalContext.current
    val back: () -> Unit = { nav.popBackStack() }
    val decks = remember(context) { deckStore(context) }
    val activeProfile = rememberActiveProfile(session, account)
    val profile by activeProfile.collectAsStateWithLifecycle()
    LaunchedEffect(profile) {
        withContext(Dispatchers.IO) {
            if (account == null) FlameReminderModule.activateGuest(context, session.userId)
            else FlameReminderModule.activate(context, profile)
        }
    }
    LaunchedEffect(session.userId, session.workspaceId, profile) {
        recordPractice(context, session, decks) { activeProfile.value }
    }
    if (account != null) {
        LaunchedEffect(session.userId, session.workspaceId) { SyncModule.watch(context, session) }
        // Pick up work done on another device while this app was in the background.
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { SyncModule.sync(context).request(session) }
    }
    val documents by remember(account, session.userId, session.workspaceId) {
        account?.services?.library?.observeDocuments(session)
            ?.map { entries -> entries.filter { !it.isDeleted && it.isReadable }.map { it.metadata } }
            ?.catch { emit(emptyList()) }
            ?: flowOf(emptyList())
    }.collectAsStateWithLifecycle(emptyList())
    val draftInbox = remember(context, account) {
        account?.let { signedIn ->
            provideCommunityDraftInbox(context) {
                signedIn.services.firebaseAuth.currentUser?.takeUnless { it.isAnonymous }?.uid
            }
        }
    }
    val openReview: (String) -> Unit = { nav.navigate("training/$DECKS?batch=${Uri.encode(it)}") }
    val openPracticeTab: () -> Unit = { nav.navigate(AppTab.PRACTICE.route) { popUpTo(AppTab.HOME.route) } }
    LaunchedEffect(openPractice) {
        if (openPractice) {
            nav.navigate(AppTab.PRACTICE.route) { launchSingleTop = true }
            onPracticeOpened()
        }
    }

    val graph: NavGraphBuilder.() -> Unit = {
        journeyRoutes(session, account, activeProfile, nav, onSignIn, openPracticeTab)
        composable(AppTab.PRACTICE.route) {
            FeatureScreen(stringResource(R.string.practice_title)) {
                StudySection(stringResource(R.string.practice_heading), stringResource(R.string.practice_description))
                if (account == null) Text(stringResource(R.string.practice_guest))
                practiceDestinations.forEach { DestinationRow(it) { route -> nav.navigate(route) } }
            }
        }
        composable("training/{section}?batch={batch}", arguments = listOf(
            navArgument("batch") { type = NavType.StringType; nullable = true; defaultValue = null },
        )) { entry ->
            val start = requireNotNull(entry.arguments?.getString("section"))
            val batch = entry.arguments?.getString("batch")
            if (account == null) {
                PracticeHost(session, decks, start, batch, onExit = back)
            } else {
                PracticeHost(
                    session, decks, start, batch, documents,
                    baseUrl = documentBackendUrl().ifBlank { null },
                    token = { account.idToken(session) },
                    community = draftInbox,
                    openComposer = { nav.navigate(solverCommunityDraftRoute(it)) },
                    onCitation = { nav.navigate(assessmentSourceRoute(it)) },
                    onExit = back,
                )
            }
        }
        if (account == null) {
            guestLibraryRoutes(session, nav, onSignIn, back)
        } else {
            accountRoutes(AppTab.ASSISTANT.route, account, sampleDocument, nav, back, profileExtras = {
                SyncPanel(viewModel { SyncViewModel(session, SyncModule.sync(context)) })
            })
            documentAnswerRoutes(account, nav, back, decks, openReview)
            assessmentSourceRoutes(account, back)
            listOf(SOLVER, SOLVER_IMAGE).forEach { route ->
                composable(route) {
                    OnlineAssessment(
                        account, documents, eventSink = null,
                        onOpenCitation = { nav.navigate(assessmentSourceRoute(it)) }, onSaveCitation = null, onBack = back,
                        flashcardInbox = decks, openReview = openReview, communityDraftInbox = draftInbox,
                        openCommunityDraft = { nav.navigate(solverCommunityDraftRoute(it)) },
                        fromImage = route == SOLVER_IMAGE,
                    )
                }
            }
            if (draftInbox != null) solverCommunityDraftRoutes(session, draftInbox, back)
            groupChatRoutes(session, nav, back)
        }
    }

    val currentRoute = nav.currentBackStackEntryAsState().value?.destination?.route
    val tab = AppTab.entries.firstOrNull { it.route == currentRoute }
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { if (tab != null) AppTabs(tab, nav) },
    ) { padding ->
        NavHost(nav, AppTab.HOME.route, Modifier.padding(padding).consumeWindowInsets(padding), builder = graph)
    }
}

/** The profile allowed to read and record study days; follows Firebase so a stale screen loses access at once. */
@Composable
private fun rememberActiveProfile(session: StudySession, account: AccountIntegration?): StateFlow<String?> {
    val auth = account?.services?.firebaseAuth
    val active = remember(session.userId, auth) {
        MutableStateFlow(if (auth == null) session.userId else auth.currentUser?.uid)
    }
    DisposableEffect(auth, active) {
        val listener = FirebaseAuth.AuthStateListener { active.value = it.currentUser?.uid }
        auth?.addAuthStateListener(listener)
        onDispose { auth?.removeAuthStateListener(listener) }
    }
    return active
}

@Composable
private fun AppTabs(active: AppTab, nav: NavHostController) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        AppTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == active,
                onClick = {
                    if (tab == AppTab.HOME) {
                        nav.popBackStack(AppTab.HOME.route, inclusive = false, saveState = true)
                    } else if (tab != active) {
                        nav.navigate(tab.route) {
                            popUpTo(AppTab.HOME.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                icon = { StudyIcon(tab.icon) },
                label = { Text(stringResource(tab.label), maxLines = 1) },
            )
        }
    }
}

private fun NavGraphBuilder.journeyRoutes(
    session: StudySession,
    account: AccountIntegration?,
    activeProfile: StateFlow<String?>,
    nav: NavHostController,
    onSignIn: (() -> Unit)?,
    openPractice: () -> Unit,
) {
    val back: () -> Unit = { nav.popBackStack() }
    composable(AppTab.HOME.route) {
        val model = calendarModel(session, activeProfile)
        val state by model.state.collectAsStateWithLifecycle()
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.refreshToday() }
        AppHome(session, account, state, onSignIn) { nav.navigate(it) { launchSingleTop = true } }
    }
    composable(calendar.route) {
        StudyCalendarScreen(calendarModel(session, activeProfile), back) { nav.navigate("journey/day/$it") }
    }
    composable("journey/day/{date}") { entry ->
        val date = entry.arguments?.getString("date") ?: return@composable
        StudyDayDetailScreen(calendarModel(session, activeProfile), date, back, openPractice)
    }
    composable(stars.route) {
        val context = LocalContext.current
        val model = viewModel {
            StarJourneyViewModel(StudyJourneyModule.journey(context, session.userId, activeProfile))
        }
        StarJourneyScreen(model, back, openPractice)
    }
    composable(reminder.route) {
        val context = LocalContext.current
        val model = viewModel {
            FlameReminderViewModel(FlameReminderModule.settings(context, session.userId, activeProfile))
        }
        FlameReminderScreen(model, back)
    }
}

@Composable
private fun calendarModel(session: StudySession, activeProfile: StateFlow<String?>): StudyCalendarViewModel {
    val context = LocalContext.current
    return viewModel(key = "calendar") {
        StudyCalendarViewModel(StudyJourneyModule.journey(context, session.userId, activeProfile))
    }
}

@Composable
private fun AppHome(
    session: StudySession,
    account: AccountIntegration?,
    journey: CalendarUiState,
    onSignIn: (() -> Unit)?,
    open: (String) -> Unit,
) {
    FeatureScreen(stringResource(R.string.app_name)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (account == null) stringResource(R.string.home_question)
                    else stringResource(R.string.home_greeting, session.displayName),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(session.workspaceName, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (account != null) {
                val label = stringResource(R.string.library_profile)
                IconButton({ open("account/profile") }, Modifier.semantics { contentDescription = label }) {
                    StudyIcon(StudyGlyph.PROFILE)
                }
            }
        }
        if (account?.ready?.isOffline == true) {
            Text(stringResource(R.string.home_offline), color = MaterialTheme.colorScheme.error)
        }
        if (account == null) GuestNotice(onSignIn)
        JourneyToday(journey) { open(calendar.route) }
        DestinationRow(stars, open)
        StartStudying { open(AppTab.ASSISTANT.route) }
        if (account != null) {
            StudySection(stringResource(R.string.home_study_section))
            listOf(solve, solveImage, groupChat).forEach { DestinationRow(it, open) }
        }
        StudySection(stringResource(R.string.home_organize_section))
        listOf(reminder, calendar).forEach { DestinationRow(it, open) }
    }
}

@Composable
private fun GuestNotice(onSignIn: (() -> Unit)?) {
    StudyPanel {
        Text(stringResource(if (onSignIn == null) R.string.guest_only_build else R.string.guest_notice))
        if (onSignIn != null) Button(onSignIn) { Text(stringResource(R.string.account_sign_in)) }
    }
}

private fun NavGraphBuilder.guestLibraryRoutes(
    session: StudySession,
    nav: NavHostController,
    onSignIn: (() -> Unit)?,
    back: () -> Unit,
) {
    composable(AppTab.ASSISTANT.route) {
        FeatureScreen(stringResource(R.string.nav_study_assistant)) {
            StudySection(stringResource(R.string.guest_library_title), stringResource(R.string.guest_library_description))
            DestinationRow(StudyDestination("account/sample", R.string.guest_sample_title,
                R.string.guest_sample_description, StudyGlyph.BOOK)) { nav.navigate(it) }
            GuestNotice(onSignIn)
        }
    }
    composable("account/sample") {
        val context = LocalContext.current
        // No Firestore paths: a guest's reading position and bookmarks stay on this device.
        val store = remember(context) { ReaderStore(context, AccountDatabase.get(context).reader(), paths = null) }
        SampleReader(session, sampleDocument, store, back)
    }
}

private fun NavGraphBuilder.groupChatRoutes(session: StudySession, nav: NavHostController, back: () -> Unit) {
    composable(GROUP_CHAT) {
        val context = LocalContext.current
        val model = viewModel {
            ConversationListViewModel(GroupChatModule.create(context, session.userId, session.workspaceId))
        }
        ConversationListScreen(model, back) { nav.navigate("$GROUP_CHAT/${Uri.encode(it)}") }
    }
    composable("$GROUP_CHAT/{id}") { entry ->
        val id = entry.arguments?.getString("id") ?: return@composable
        val context = LocalContext.current
        val model = viewModel {
            val chat = GroupChatModule.create(context, session.userId, session.workspaceId)
            ChatRoomViewModel(chat, id, GroupChatModule.files(context, session, chat))
        }
        ChatRoomScreen(model, back)
    }
}
