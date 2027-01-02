package com.example.dailylearn.feature.community.presentation

import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.domain.model.community.CommunityDraft
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.debug.documentBackendUrl
import com.example.dailylearn.di.COMMUNITY_BOARD_ROUTE
import com.example.dailylearn.di.CommunityDecks
import com.example.dailylearn.di.authenticatedCommunityRoutes
import com.example.dailylearn.di.provideCommunityDraftInbox
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.community.data.HttpCommunityBoard
import com.example.dailylearn.feature.community.domain.CommunityPostContent
import com.example.dailylearn.feature.community.domain.ContentType
import com.example.dailylearn.feature.community.domain.ReportTarget
import com.example.dailylearn.feature.flashcard.data.deckStore
import com.example.dailylearn.ui.theme.DailyLearnTheme
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class AuthenticatedCommunityTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun savedPostOpensOriginalAndCanBeUnsavedAfterRemoval() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("communityBoardAcceptance") == "true")
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = instrumentation.targetContext
        val services = AccountServices.get(context)
        val auth = services.firebaseAuth
        val password = UUID.randomUUID().toString()
        val emails = mutableListOf<String>()
        val showCommunity = mutableStateOf(true)

        fun createAccount(role: String) = runBlocking {
            val email = "$role-$password@example.invalid"
            val user = requireNotNull(auth.createUserWithEmailAndPassword(email, password).await().user)
            emails += email
            StudySession(user.uid, role, "community-$password", "Calculus")
        }
        fun board(session: StudySession) = HttpCommunityBoard(documentBackendUrl(), true, session) {
            if (auth.currentUser?.uid != session.userId) throw StudyDataException(ErrorCode.UNAUTHENTICATED)
            requireNotNull(services.auth.idToken())
        }
        fun waitFor(label: String) = compose.waitUntil(15_000) {
            compose.onAllNodes(hasText(label)).fetchSemanticsNodes().isNotEmpty()
        }
        fun text(id: Int) = context.getString(id)

        try {
            val author = createAccount("author")
            val publisher = board(author)
            val body = "Quy tắc lũy thừa $password"
            val post = runBlocking {
                publisher.acceptTerms(publisher.terms().version)
                publisher.publish(author, "bookmark", CommunityPostContent(CommunityDraft.PostType.SOLUTION, body))
            }
            val reader = createAccount("reader")
            val receiver = board(reader)
            runBlocking { assertTrue(receiver.toggleSave(post.id, true)) }
            val inbox = provideCommunityDraftInbox(context) { auth.currentUser?.uid }
            val decks = CommunityDecks(deckStore(context), reader)

            compose.setContent {
                DailyLearnTheme {
                    if (showCommunity.value) {
                        val nav = rememberNavController()
                        NavHost(nav, startDestination = COMMUNITY_BOARD_ROUTE) {
                            authenticatedCommunityRoutes(reader, inbox, receiver, decks,
                                { nav.navigate(it) }, { nav.popBackStack() }, {})
                        }
                    }
                }
            }
            val saved = text(R.string.community_saved_posts)
            val open = text(R.string.community_open_original_post)
            val unavailable = text(R.string.community_post_unavailable)
            waitFor(saved)
            compose.onNodeWithText(saved).performClick()
            waitFor(open)
            compose.onNodeWithText(open).performClick()
            waitFor(text(R.string.community_comments))
            compose.onNodeWithText(body).assertExists()

            compose.onNodeWithText(text(R.string.back)).performClick()
            waitFor(open)
            runBlocking {
                auth.signInWithEmailAndPassword(emails.first(), password).await()
                assertTrue(publisher.savedPosts().items.isEmpty())
                publisher.deletePost(post.id)
                auth.signInWithEmailAndPassword(emails.last(), password).await()
            }
            compose.onNodeWithText(open).performClick()
            waitFor(unavailable)
            compose.onNodeWithText(body).assertDoesNotExist()
            compose.onNodeWithText(text(R.string.community_comments)).assertDoesNotExist()

            compose.onNodeWithText(text(R.string.back)).performClick()
            waitFor(text(R.string.community_unsave))
            compose.onNodeWithText(unavailable).assertExists()
            compose.onNodeWithText(open).assertDoesNotExist()
            compose.onNodeWithText(body).assertDoesNotExist()
            compose.onNodeWithText(text(R.string.community_unsave)).performClick()
            waitFor(text(R.string.community_feed_empty))
            assertTrue(runBlocking { receiver.savedPosts().items.isEmpty() })
        } finally {
            compose.runOnIdle { showCommunity.value = false }
            runBlocking {
                emails.reversed().forEach { email ->
                    auth.signInWithEmailAndPassword(email, password).await().user?.delete()?.await()
                }
            }
            auth.signOut()
        }
    }

    @Test
    fun readerCanCommentAndOnlyQuestionAuthorCanResolveFromThread() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("communityBoardAcceptance") == "true")
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = instrumentation.targetContext
        val services = AccountServices.get(context)
        val auth = services.firebaseAuth
        val password = UUID.randomUUID().toString()
        val emails = mutableListOf<String>()

        fun createAccount(role: String) = runBlocking {
            val email = "$role-$password@example.invalid"
            val user = requireNotNull(auth.createUserWithEmailAndPassword(email, password).await().user)
            emails += email
            StudySession(user.uid, role, "community-$password", "Calculus")
        }
        fun board(session: StudySession) = HttpCommunityBoard(documentBackendUrl(), true, session) {
            requireNotNull(services.auth.idToken())
        }

        val thread = mutableStateOf<Pair<StudySession, String>?>(null)
        compose.setContent {
            DailyLearnTheme {
                thread.value?.let { (session, postId) ->
                    key(session.userId, postId) {
                        val activeBoard = androidx.compose.runtime.remember(session) { board(session) }
                        CommunityThreadScreen(activeBoard, postId, session.userId, {}, {})
                    }
                }
            }
        }
        fun open(session: StudySession, postId: String) = compose.runOnIdle { thread.value = session to postId }
        fun waitFor(text: String) = compose.waitUntil(15_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
        fun label(id: Int) = context.getString(id)
        val mark = label(R.string.community_mark_resolved)
        val resolved = label(R.string.community_resolved)
        val reply = "Dùng quy tắc lũy thừa."
        val question = "Đạo hàm của x² bằng bao nhiêu?"
        val solution = "Đạo hàm của x² bằng 2x."

        try {
            val author = createAccount("author")
            val authorBoard = board(author)
            val (questionId, solutionId) = runBlocking {
                authorBoard.acceptTerms(authorBoard.terms().version)
                val asked = authorBoard.publish(author, "question", CommunityPostContent(CommunityDraft.PostType.QUESTION, question))
                val shared = authorBoard.publish(author, "solution", CommunityPostContent(CommunityDraft.PostType.SOLUTION, solution))
                asked.id to shared.id
            }
            open(author, solutionId)
            waitFor(solution)
            compose.onNodeWithText(mark).assertDoesNotExist()

            val reader = createAccount("reader")
            val readerBoard = board(reader)
            runBlocking { readerBoard.acceptTerms(readerBoard.terms().version) }
            open(reader, questionId)
            waitFor(question)
            compose.onNodeWithText(mark).assertDoesNotExist()
            val send = compose.onNodeWithText(label(R.string.community_send_comment))
            send.assertIsNotEnabled()
            compose.onNodeWithText(label(R.string.community_comment_hint)).performScrollTo().performTextReplacement(reply)
            send.performScrollTo().performClick()
            waitFor(reply)
            val forbidden = assertThrows(StudyDataException::class.java) {
                runBlocking { readerBoard.setResolved(questionId, true) }
            }
            assertEquals(ErrorCode.FORBIDDEN, forbidden.code)

            runBlocking { auth.signInWithEmailAndPassword(emails.first(), password).await() }
            open(author, questionId)
            waitFor(reply)
            compose.onNodeWithText(mark).performScrollTo().performClick()
            waitFor(resolved)
            assertTrue(runBlocking { authorBoard.ownedPosts().items.single { it.id == questionId }.resolved })

            runBlocking { auth.signInWithEmailAndPassword(emails.last(), password).await() }
            open(reader, questionId)
            waitFor(resolved)
            compose.onNodeWithText(label(R.string.community_mark_unresolved)).assertDoesNotExist()
        } finally {
            compose.runOnIdle { thread.value = null }
            runBlocking {
                emails.reversed().forEach { email ->
                    auth.signInWithEmailAndPassword(email, password).await().user?.delete()?.await()
                }
            }
            auth.signOut()
        }
    }

    @Test
    fun confirmedDraftAndDeckReachSecondAccountAndCopiesRemainPrivate() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("communityBoardAcceptance") == "true")
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = instrumentation.targetContext
        val services = AccountServices.get(context)
        val auth = services.firebaseAuth
        val key = UUID.randomUUID().toString()
        val store = deckStore(context)
        val inbox = provideCommunityDraftInbox(context) { auth.currentUser?.uid }
        val users = mutableListOf<String>()
        suspend fun register(role: String): StudySession {
            val email = "$role-$key@example.invalid"
            val user = requireNotNull(auth.createUserWithEmailAndPassword(email, key).await().user)
            users += email
            return StudySession(user.uid, role, "community-$key", "Calculus")
        }
        fun board(session: StudySession) = HttpCommunityBoard(documentBackendUrl(), true, session) {
            if (auth.currentUser?.uid != session.userId) throw StudyDataException(ErrorCode.UNAUTHENTICATED)
            requireNotNull(services.auth.idToken())
        }
        val author = runBlocking { register("author") }
        val publisher = board(author)
        val original = "Áp dụng quy tắc lũy thừa $key"
        val edited = "Hạ số mũ và giảm số mũ đi 1 $key"
        try {
            val draftId = runBlocking {
                publisher.acceptTerms(publisher.terms().version)
                inbox.submit(author, CommunityDraft(key, CommunityDraft.Origin.SOLUTION,
                    CommunityDraft.PostType.SOLUTION, original, 0, "Đạo hàm", "Toán"))
            }
            val model = mutableStateOf<CommunityComposerViewModel?>(null)
            compose.setContent {
                DailyLearnTheme { model.value?.let { CommunityComposerScreen(it, {}) } }
            }
            fun open() = compose.runOnIdle {
                model.value = CommunityComposerViewModel(author, inbox, publisher, draftId)
            }
            fun waitForBody() = compose.waitUntil(15_000) {
                compose.onAllNodes(hasText(original)).fetchSemanticsNodes().isNotEmpty()
            }
            open()
            waitForBody()
            compose.onNodeWithTag(COMMUNITY_BODY_FIELD).performTextReplacement(edited)
            compose.runOnIdle { model.value = null }
            runBlocking {
                assertEquals(original, inbox.get(author, draftId)?.body)
                assertFalse(publisher.listPosts(author).any { it.content.body == edited })
            }

            open()
            waitForBody()
            compose.onNodeWithTag(COMMUNITY_BODY_FIELD).performTextReplacement(edited)
            compose.onNodeWithText(context.getString(R.string.community_publish)).performScrollTo().performClick()
            assertFalse(runBlocking { publisher.listPosts(author).any { it.content.body == edited } })
            compose.onNodeWithText(context.getString(R.string.community_confirm_publish)).performClick()
            val publishedText = context.getString(R.string.community_published)
            compose.waitUntil(20_000) {
                compose.onAllNodes(hasText(publishedText)).fetchSemanticsNodes().isNotEmpty()
            }

            val post = runBlocking { publisher.listPosts(author).single { it.content.body == edited } }
            val originalDeck = runBlocking {
                store.saveDeck(author, null, "Đạo hàm $key", "Toán").also { id ->
                    store.saveCard(author, id, null, "Đạo hàm của x²?", "2x")
                }
            }
            val adapter = CommunityDecks(store, author)
            val sharedId = runBlocking {
                publisher.publishDeck(key, adapter.read(originalDeck))
                val shared = publisher.decks().items.single { it.title == "Đạo hàm $key" }
                store.remove(author, originalDeck)
                shared.id
            }
            val reader = runBlocking { register("reader") }
            val receiver = board(reader)
            runBlocking {
                assertNull(inbox.get(reader, draftId))
                assertEquals(post, receiver.post(post.id))
                assertEquals("2x", receiver.deck(sharedId).content.cards.single().answer)
                val decks = CommunityDecks(store, reader)
                val first = decks.importDeck(receiver.deck(sharedId))
                val second = decks.importDeck(receiver.deck(sharedId))
                assertNotEquals(originalDeck, first.deckId)
                assertEquals(first.deckId, second.deckId)
                assertTrue(second.alreadyImported)
                assertEquals("2x", store.read(reader, first.deckId).cards.single().answer)
                val target = ReportTarget(ContentType.POST, post.id)
                val report = receiver.report(target)
                val duplicate = receiver.report(target)
                assertEquals(report.id, duplicate.id)
                assertTrue(duplicate.alreadyReported)
                receiver.setBlocked(author.userId, true)
                assertFalse(receiver.listPosts(reader).any { it.id == post.id })
                assertFalse(receiver.decks().items.any { it.id == sharedId })
                assertEquals("2x", store.read(reader, first.deckId).cards.single().answer)
                receiver.setBlocked(author.userId, false)
                assertEquals(post, receiver.post(post.id))
            }
        } finally {
            runBlocking {
                users.reversed().forEach { email ->
                    auth.signInWithEmailAndPassword(email, key).await().user?.delete()?.await()
                }
            }
            auth.signOut()
        }
    }
}
