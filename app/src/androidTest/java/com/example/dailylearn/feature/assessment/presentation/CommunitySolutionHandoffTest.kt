package com.example.dailylearn.feature.assessment.presentation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.debug.documentBackendUrl
import com.example.dailylearn.debug.solverCommunityDraftRoute
import com.example.dailylearn.debug.solverCommunityDraftRoutes
import com.example.dailylearn.di.provideCommunityDraftInbox
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.community.data.HttpCommunityBoard
import com.example.dailylearn.feature.community.presentation.COMMUNITY_BODY_FIELD
import com.example.dailylearn.ui.theme.DailyLearnTheme
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class CommunitySolutionHandoffTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun discardsUnsavedSolutionEditsAndPublishesReviewedDraftOnlyAfterConfirmation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("communityHandoffAcceptance") == "true")
        assumeTrue(InstrumentationRegistry.getArguments().getString("communityBoardAcceptance") == "true")
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = instrumentation.targetContext
        val services = AccountServices.get(context)
        val auth = services.firebaseAuth
        val key = UUID.randomUUID().toString()
        val emails = mutableListOf<String>()
        val inbox = provideCommunityDraftInbox(context) { auth.currentUser?.uid }
        fun register(role: String) = runBlocking {
            val email = "$role-$key@example.invalid"
            val user = requireNotNull(auth.createUserWithEmailAndPassword(email, key).await().user)
            emails += email
            StudySession(user.uid, role, "solution-$key", "Math")
        }
        fun board(session: StudySession) = HttpCommunityBoard(documentBackendUrl(), true, session) {
            check(auth.currentUser?.uid == session.userId)
            requireNotNull(services.auth.idToken())
        }
        fun awaitText(text: String) {
            compose.waitUntil(20_000) {
                compose.onAllNodes(hasText(text)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
        }
        fun click(id: Int, scroll: Boolean = false) {
            val button = hasText(context.getString(id)) and hasClickAction()
            compose.waitUntil(20_000) { compose.onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
            val node = compose.onNode(button)
            if (scroll) node.performScrollTo()
            node.performClick()
        }
        val selected = "Áp dụng quy tắc lũy thừa $key."
        val excluded = "Only the selected paragraph should leave the solution preview."
        val solution = "$selected $excluded"
        val reviewed = "$selected Hạ số mũ xuống trước."
        val reopen = "Reopen saved draft"
        val receipt = AtomicReference<String>()
        try {
            val author = register("author")
            val publisher = board(author)
            runBlocking { publisher.acceptTerms(publisher.terms().version) }
            compose.setContent {
                DailyLearnTheme {
                    val nav = rememberNavController()
                    var savedId by remember { mutableStateOf<String?>(null) }
                    var pendingRoute by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(pendingRoute) {
                        val id = pendingRoute ?: return@LaunchedEffect
                        pendingRoute = null
                        nav.navigate(solverCommunityDraftRoute(id))
                    }
                    NavHost(nav, "solution") {
                        composable("solution") {
                            Column {
                                SolutionDraftAction("Tìm đạo hàm của x²", solution, onOpenCommunityDraft = {
                                    val id = inbox.submit(author, it)
                                    savedId = id
                                    receipt.set(id)
                                    pendingRoute = id
                                })
                                savedId?.let { id ->
                                    TextButton(onClick = { pendingRoute = id }) { Text(reopen) }
                                }
                            }
                        }
                        solverCommunityDraftRoutes(author, inbox, posts = publisher) { nav.popBackStack() }
                    }
                }
            }
            click(R.string.assessment_draft_open)
            compose.onNode(hasText(solution))
                .performSemanticsAction(SemanticsActions.SetSelection) { it(0, selected.length, false) }
            click(R.string.assessment_draft_community)
            assertNull(receipt.get())
            click(R.string.assessment_draft_open_composer)
            awaitText(selected)
            val draftId = requireNotNull(receipt.get())
            assertEquals(CommunityDraft.Origin.SOLUTION, runBlocking { inbox.get(author, draftId)?.origin })
            compose.onNodeWithTag(COMMUNITY_BODY_FIELD).performTextReplacement(reviewed)
            click(R.string.back)
            click(R.string.community_discard)
            awaitText(reopen)
            runBlocking {
                assertEquals(selected, inbox.get(author, draftId)?.body)
                assertTrue(publisher.listPosts(author).none { it.content.body.contains(key) })
            }
            compose.onNodeWithText(reopen).performClick()
            awaitText(selected)
            compose.onNodeWithTag(COMMUNITY_BODY_FIELD).performTextReplacement(reviewed)
            click(R.string.community_publish, scroll = true)
            awaitText(context.getString(R.string.community_confirm_message))
            assertTrue(runBlocking { publisher.listPosts(author).none { it.content.body.contains(key) } })
            click(R.string.community_confirm_publish)
            awaitText(context.getString(R.string.community_published))
            click(R.string.community_done)
            awaitText(reopen)

            val reader = register("reader")
            val receiver = board(reader)
            runBlocking {
                assertNull(inbox.get(reader, draftId))
                val post = receiver.listPosts(reader).single { it.content.body.contains(key) }
                assertEquals(author.userId, post.authorId)
                assertEquals(CommunityDraft.PostType.SOLUTION, post.content.type)
                assertEquals(reviewed, post.content.body)
            }
        } finally {
            runBlocking {
                emails.reversed().forEach { email ->
                    auth.signInWithEmailAndPassword(email, key).await().user?.delete()?.await()
                }
            }
            auth.signOut()
        }
    }

    @Test
    fun savesOnlyTheSelectedSolutionInTheSignedInUsersInbox() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("communityHandoffAcceptance") == "true")
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = instrumentation.targetContext
        val auth = AccountServices.get(context).firebaseAuth
        val id = UUID.randomUUID().toString()
        val user = runBlocking {
            requireNotNull(auth.createUserWithEmailAndPassword("$id@example.invalid", id).await().user)
        }
        val session = StudySession(user.uid, "Test", "solution-handoff", "Math")
        val inbox = provideCommunityDraftInbox(context) { auth.currentUser?.uid }
        val openedDraft = AtomicReference<String>()
        val selected = "Apply the power rule."
        val solution = "$selected The derivative is 2x."
        try {
            compose.setContent {
                DailyLearnTheme {
                    val nav = rememberNavController()
                    var draftId by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(draftId) {
                        val receipt = draftId ?: return@LaunchedEffect
                        draftId = null
                        nav.navigate(solverCommunityDraftRoute(receipt))
                        openedDraft.set(receipt)
                    }
                    NavHost(
                        nav, startDestination = "solution",
                        enterTransition = { EnterTransition.None },
                        exitTransition = { ExitTransition.None },
                    ) {
                        composable("solution") {
                            SolutionDraftAction("Differentiate x².", solution, onOpenCommunityDraft = {
                                draftId = inbox.submit(session, it)
                            })
                        }
                        solverCommunityDraftRoutes(session, inbox) { nav.popBackStack() }
                    }
                }
            }
            compose.onNodeWithText(context.getString(R.string.assessment_draft_open)).performClick()
            compose.onNode(hasText(solution))
                .performSemanticsAction(SemanticsActions.SetSelection) { it(0, selected.length, false) }
            compose.onNodeWithText(context.getString(R.string.assessment_draft_community)).performClick()
            assertNull(openedDraft.get())
            compose.onNodeWithText(context.getString(R.string.assessment_draft_open_composer)).performClick()
            compose.waitUntil(30_000) { openedDraft.get() != null }
            compose.waitForIdle()
            val receipt = requireNotNull(openedDraft.get())
            val edited = "$selected Start with the exponent."
            runBlocking {
                val saved = requireNotNull(inbox.get(session, receipt))
                assertEquals(CommunityDraft.Origin.SOLUTION, saved.origin)
                assertEquals(CommunityDraft.PostType.SOLUTION, saved.postType)
                assertEquals(selected, saved.body)
                assertNull(inbox.get(session.copy(workspaceId = "other-workspace"), receipt))
            }
            compose.waitUntil(30_000) {
                compose.onAllNodes(hasTestTag(COMMUNITY_BODY_FIELD)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(context.getString(R.string.community_publish)).assertDoesNotExist()
            compose.onNodeWithTag(COMMUNITY_BODY_FIELD).performTextReplacement(edited)
            val save = compose.onNodeWithText(context.getString(R.string.community_save_private_draft))
            save.performScrollTo().performClick()
            compose.waitUntil(30_000) { runBlocking { inbox.get(session, receipt)?.body == edited } }
            save.assertIsNotEnabled()
            assertEquals(receipt, runBlocking { inbox.get(session, receipt)?.draftId })
        } finally {
            runBlocking { user.delete().await() }
            auth.signOut()
        }
    }
}
