package com.example.dailylearn.feature.assessment.presentation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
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
import com.example.dailylearn.debug.solverCommunityDraftRoute
import com.example.dailylearn.debug.solverCommunityDraftRoutes
import com.example.dailylearn.di.provideCommunityDraftInbox
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.community.presentation.COMMUNITY_BODY_FIELD
import com.example.dailylearn.ui.theme.DailyLearnTheme
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class CommunitySolutionHandoffTest {
    @get:Rule
    val compose = createComposeRule()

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
