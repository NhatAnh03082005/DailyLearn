package com.example.dailylearn.feature.community.presentation

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.MainActivity
import com.example.dailylearn.R
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.debug.documentBackendUrl
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.community.data.HttpCommunityBoard
import com.example.dailylearn.feature.community.domain.CommunityPost
import com.example.dailylearn.feature.community.domain.CommunityPostContent
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class CommunityReactionSharingTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val services by lazy { AccountServices.get(context) }
    private lateinit var board: HttpCommunityBoard
    private lateinit var post: CommunityPost
    private var tracksIntents = false

    @Before
    fun publishSamplePost() {
        assumeTrue(BuildConfig.FIREBASE_AUTH && FirebaseEnvironment.usesEmulator)
        assumeTrue(InstrumentationRegistry.getArguments().getString("communityBoardAcceptance") == "true")
        val key = UUID.randomUUID().toString()
        runBlocking {
            val user = services.auth.register("Reaction QA", "reaction-$key@example.invalid", key)
            val session = StudySession(user.userId, "Reaction QA", "test-workspace", "Calculus")
            board = HttpCommunityBoard(documentBackendUrl(), true, session) {
                requireNotNull(services.auth.idToken())
            }
            board.acceptTerms(board.terms().version)
            post = board.publish(session, key, CommunityPostContent(
                CommunityDraft.PostType.SOLUTION, "The derivative of x² is 2x.", "Power rule", "QA $key",
            ))
        }
    }

    @After
    fun clearTestAccount() {
        if (tracksIntents) Intents.release()
        if (::board.isInitialized) {
            runBlocking { services.firebaseAuth.currentUser?.delete()?.await() }
            services.auth.signOut()
        }
    }

    @Test
    fun rapidLikesAndUnlikesSurviveClosingAndReopeningTheApp() {
        repeat(2) { round ->
            ActivityScenario.launch(MainActivity::class.java).use {
                openPost()
                val initial = round == 1
                val before = likeLabel(initial, round)
                buttonInFeed(before).performTouchInput {
                    repeat(3) { click() }
                }
                awaitText(likeLabel(!initial, 1 - round))
                val current = runBlocking { board.post(post.id) }
                assertEquals(!initial, current.likedByViewer)
                assertEquals(1 - round, current.likeCount)
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            openPost()
            awaitText(likeLabel(false, 0))
        }
    }

    @Test
    fun cancelsTheSystemSharesheetAndReturnsToTheSamePost() {
        trackIntents()
        val automation = instrumentation.uiAutomation
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            openPost()
            buttonInFeed(label(R.string.community_share)).performClick()
            compose.waitUntil(20_000) { chooserIntents().isNotEmpty() }
            val chooser = chooserIntents().single()
            val send = requireNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
            assertEquals(Intent.ACTION_SEND, send.action)
            assertEquals("text/plain", send.type)
            assertEquals(
                "${post.content.title}\n${post.content.subject}\n\n${post.content.body}",
                send.getStringExtra(Intent.EXTRA_TEXT),
            )
            compose.waitUntil(20_000) {
                automation.rootInActiveWindow?.packageName?.toString()?.let { it != context.packageName } == true
            }
            assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
            compose.waitUntil(20_000) {
                scenario.state == Lifecycle.State.RESUMED &&
                    automation.rootInActiveWindow?.packageName?.toString() == context.packageName
            }
            awaitText(post.content.body).assertIsDisplayed()
            assertEquals(0, Intents.getIntents().count { it.action == Intent.ACTION_SEND })
            assertEquals(0, runBlocking { board.post(post.id).likeCount })
        }
    }

    @Test
    fun refusesToShareAnUnavailablePostStillVisibleInTheFeed() {
        trackIntents()
        Intents.intending(hasAction(Intent.ACTION_CHOOSER)).respondWith(ActivityResult(Activity.RESULT_CANCELED, null))
        ActivityScenario.launch(MainActivity::class.java).use {
            openPost()
            val share = buttonInFeed(label(R.string.community_share))
            runBlocking { board.deletePost(post.id) }
            share.performClick()
            val unavailable = label(R.string.community_post_unavailable)
            compose.waitUntil(20_000) {
                chooserIntents().isNotEmpty() || compose.onAllNodes(hasText(unavailable)).fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals("An unavailable post must not open the Sharesheet", 0, chooserIntents().size)
            awaitText(unavailable)
        }
    }

    private fun openPost() {
        val entry = label(R.string.community_entry)
        awaitText(entry).performScrollTo().performClick()
        val filter = label(R.string.community_filter_subject)
        awaitText(filter).performTextReplacement(requireNotNull(post.content.subject))
        awaitText(post.content.body)
    }

    private fun buttonInFeed(text: String): SemanticsNodeInteraction {
        val button = hasText(text) and hasClickAction()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(button)
        return compose.onNode(button)
    }

    private fun awaitText(text: String): SemanticsNodeInteraction {
        compose.waitUntil(30_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        return compose.onNodeWithText(text)
    }

    private fun likeLabel(liked: Boolean, count: Int) =
        context.getString(if (liked) R.string.community_unlike else R.string.community_like, count)

    private fun label(id: Int) = context.getString(id)

    private fun trackIntents() {
        Intents.init()
        tracksIntents = true
    }

    private fun chooserIntents() = Intents.getIntents().filter { it.action == Intent.ACTION_CHOOSER }
}
