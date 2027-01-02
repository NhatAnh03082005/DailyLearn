package com.example.dailylearn.feature.community.presentation

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.NavHostController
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
import com.example.dailylearn.di.COMMUNITY_BOARD_ROUTE
import com.example.dailylearn.di.CommunityDecks
import com.example.dailylearn.di.PracticeHost
import com.example.dailylearn.di.authenticatedCommunityRoutes
import com.example.dailylearn.di.provideCommunityDraftInbox
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.community.data.HttpCommunityBoard
import com.example.dailylearn.feature.community.domain.CommunityBoard
import com.example.dailylearn.feature.community.domain.CommunityDeck
import com.example.dailylearn.feature.community.domain.CommunityDeckContent
import com.example.dailylearn.feature.community.domain.PublicCard
import com.example.dailylearn.feature.flashcard.data.deckStore
import com.example.dailylearn.feature.practice.domain.sampleExam
import com.example.dailylearn.ui.theme.DailyLearnTheme
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class CommunityPracticeAcceptanceTest {
    @get:Rule val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun retriesDeckImportRunsTenCardQuizAndOpensDraftFromSampleExamMistake() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("communityBoardAcceptance") == "true")
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val services = AccountServices.get(context)
        val auth = services.firebaseAuth
        val key = UUID.randomUUID().toString()
        val emails = mutableListOf<String>()
        val store = deckStore(context)
        val inbox = provideCommunityDraftInbox(context) { auth.currentUser?.uid }
        val controller = AtomicReference<NavHostController>()
        val openedDraft = AtomicReference<String>()
        val mounted = mutableStateOf(false)
        fun register(role: String) = runBlocking {
            val email = "$role-$key@example.invalid"
            val user = requireNotNull(auth.createUserWithEmailAndPassword(email, key).await().user)
            emails += email
            StudySession(user.uid, role, "practice-$key", "Math")
        }
        fun board(session: StudySession, endpoint: String = documentBackendUrl()) =
            HttpCommunityBoard(endpoint, true, session) {
                check(auth.currentUser?.uid == session.userId)
                requireNotNull(services.auth.idToken())
            }

        val title = "C4 practice $key"
        val subject = "Multiplication QA"
        val cards = (1..10).map { PublicCard("13 × $it", (13 * it).toString()) }
        try {
            val author = register("author")
            val publisher = board(author)
            val original = runBlocking {
                publisher.acceptTerms(publisher.terms().version)
                val originalId = store.saveDeck(author, null, title, subject)
                cards.forEach { store.saveCard(author, originalId, null, it.question, it.answer) }
                publisher.publishDeck(key, CommunityDecks(store, author).read(originalId))
                originalId
            }
            val reader = register("reader")
            val receiver = board(reader)
            val offline = board(reader, "http://127.0.0.1:1")
            val failNextRead = AtomicBoolean(false)
            val network = object : CommunityBoard by receiver {
                override suspend fun deck(id: String): CommunityDeck =
                    if (failNextRead.getAndSet(false)) offline.deck(id) else receiver.deck(id)
            }
            val adapter = CommunityDecks(store, reader)
            val existing = deckIds(reader)
            mounted.value = true
            compose.setContent {
                if (mounted.value) DailyLearnTheme {
                    val nav = rememberNavController()
                    var pendingDraft by remember { mutableStateOf<String?>(null) }
                    SideEffect { controller.set(nav) }
                    LaunchedEffect(pendingDraft) {
                        val id = pendingDraft ?: return@LaunchedEffect
                        pendingDraft = null
                        nav.navigate(solverCommunityDraftRoute(id))
                    }
                    NavHost(nav, COMMUNITY_BOARD_ROUTE) {
                        authenticatedCommunityRoutes(reader, inbox, network, adapter,
                            { nav.navigate(it) }, { nav.popBackStack() }, { nav.navigate("practice/decks") })
                        listOf("decks", "exams").forEach { section ->
                            composable("practice/" + section) {
                                PracticeHost(reader, store, start = section, community = inbox, openComposer = { id ->
                                    openedDraft.set(id)
                                    pendingDraft = id
                                })
                            }
                        }
                        solverCommunityDraftRoutes(reader, inbox, posts = receiver) { nav.popBackStack() }
                    }
                }
            }
            awaitText(label(R.string.community_feed_title))
            click(R.string.community_my_posts)
            awaitRoute(controller, "$COMMUNITY_BOARD_ROUTE/mine")
            click(R.string.back)
            click(R.string.community_saved_posts)
            awaitText(label(R.string.community_saved_posts))
            awaitRoute(controller, "$COMMUNITY_BOARD_ROUTE/saved")
            click(R.string.back)
            click(R.string.community_new_post)
            awaitText(label(R.string.community_compose_title))
            click(R.string.back)
            click(R.string.community_deck_library)
            awaitText(label(R.string.community_deck_library))

            val preview = button(R.string.community_deck_preview) and hasAnySibling(hasText(title))
            fun openDeck() {
                awaitText(title)
                compose.onNode(hasScrollToIndexAction()).performScrollToNode(preview)
                compose.onNode(preview).performClick()
                awaitText(label(R.string.community_deck_add))
            }
            openDeck()
            failNextRead.set(true)
            click(R.string.community_deck_add)
            awaitText(label(R.string.community_retry))
            assertEquals(existing, deckIds(reader))
            click(R.string.community_retry)
            awaitText(label(R.string.community_deck_added))
            val imported = runBlocking { store.decks(reader).single { it.id !in existing } }
            assertNotEquals(original, imported.id)
            assertEquals(cards.map { it.question }, imported.cards.map { it.question })
            assertEquals(cards.map { it.answer }, imported.cards.map { it.answer })
            assertFalse(deckIds(reader.copy(workspaceId = "other-workspace")).contains(imported.id))

            click(R.string.back)
            openDeck()
            click(R.string.community_deck_add)
            awaitText(label(R.string.community_deck_added))
            assertEquals(existing + imported.id, deckIds(reader))
            click(R.string.community_deck_practice)
            awaitText(title)
            val selectDeck = hasText(title) and hasClickAction() and isEnabled()
            if (compose.onAllNodes(selectDeck).fetchSemanticsNodes().isNotEmpty()) {
                compose.onNode(selectDeck).performClick()
            }
            scrollTo(button(R.string.decks_study))
            click(R.string.decks_study)
            cards.forEachIndexed { index, card ->
                awaitText(card.question)
                click(R.string.decks_flip)
                awaitText(card.answer)
                click(if (index == cards.lastIndex) R.string.decks_quiz else R.string.decks_next)
            }
            click(R.string.attempt_start, scroll = true)
            cards.forEachIndexed { index, card ->
                awaitText(context.getString(R.string.attempt_progress, index + 1, cards.size))
                awaitText(card.question)
                val answer = if (index == 0) cards.drop(1).first {
                    compose.onAllNodesWithText(it.answer).fetchSemanticsNodes().isNotEmpty()
                }.answer else card.answer
                compose.onNode(hasText(answer) and hasClickAction()).performScrollTo().performClick()
                if (index != cards.lastIndex) click(R.string.attempt_next, scroll = true)
            }
            click(R.string.attempt_submit, scroll = true)
            compose.onAllNodes(button(R.string.attempt_submit)).onLast().performClick()
            awaitText(context.getString(R.string.attempt_counts, 9, 1, 0))

            compose.runOnIdle { controller.get().navigate("practice/exams") }
            click(R.string.exam_library_start, scroll = true)
            click(R.string.attempt_start, scroll = true)
            val mistake = sampleExam.questions.first()
            awaitText(mistake.prompt)
            val wrong = mistake.options.first { it.id != mistake.correctOptionId }.text
            compose.onNode(hasText(wrong) and hasClickAction()).performScrollTo().performClick()
            click(R.string.attempt_submit, scroll = true)
            compose.onAllNodes(button(R.string.attempt_submit)).onLast().performClick()
            awaitText(context.getString(R.string.attempt_counts, 0, 1, sampleExam.questions.size - 1))
            click(R.string.attempt_notebook)
            awaitText(label(R.string.attempt_ask))
            scrollTo(button(R.string.attempt_ask))
            click(R.string.attempt_ask)
            val editor = hasSetTextAction() and isEnabled()
            compose.waitUntil(20_000) { compose.onAllNodes(editor).fetchSemanticsNodes().isNotEmpty() }
            val question = mistake.prompt + " Mình cần giải thích bước đầu $key."
            compose.onNode(editor).performTextReplacement(question)
            click(R.string.practice_save_draft)
            awaitText(label(R.string.community_compose_title))
            awaitText(question)
            compose.onNodeWithTag(COMMUNITY_BODY_FIELD).assertExists()
            val draftId = requireNotNull(openedDraft.get())
            runBlocking {
                val draft = requireNotNull(inbox.get(reader, draftId))
                assertEquals(CommunityDraft.Origin.WRONG_ANSWER, draft.origin)
                assertEquals(CommunityDraft.PostType.QUESTION, draft.postType)
                assertEquals(question, draft.body)
                assertNull(inbox.get(reader.copy(workspaceId = "other-workspace"), draftId))
                assertTrue(receiver.listPosts(reader).none { it.content.body == question })
            }
            click(R.string.back)
            awaitText(label(R.string.attempt_notebook))
        } finally {
            if (mounted.value) {
                compose.runOnIdle { mounted.value = false }
                compose.waitForIdle()
            }
            runBlocking {
                emails.reversed().forEach { email ->
                    auth.signInWithEmailAndPassword(email, key).await().user?.delete()?.await()
                }
            }
            auth.signOut()
        }
    }

    private fun deckIds(session: StudySession) = runBlocking { deckStore(context).decks(session).map { it.id }.toSet() }
    private fun label(id: Int) = context.getString(id)
    private fun button(id: Int) = hasText(label(id)) and hasClickAction()
    private fun awaitRoute(controller: AtomicReference<NavHostController>, expected: String) {
        compose.waitUntil(20_000) { compose.runOnIdle { controller.get()?.currentDestination?.route == expected } }
    }
    private fun awaitText(text: String) {
        compose.waitUntil(25_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }
    private fun scrollTo(matcher: SemanticsMatcher) {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
    }
    private fun click(id: Int, scroll: Boolean = false) {
        val target = button(id)
        compose.waitUntil(20_000) { compose.onAllNodes(target).fetchSemanticsNodes().isNotEmpty() }
        val node = compose.onNode(target)
        if (scroll) node.performScrollTo()
        node.performClick()
    }
}
