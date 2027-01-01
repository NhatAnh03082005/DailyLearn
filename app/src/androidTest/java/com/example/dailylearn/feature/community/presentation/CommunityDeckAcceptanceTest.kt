package com.example.dailylearn.feature.community.presentation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.debug.documentBackendUrl
import com.example.dailylearn.di.CommunityDecks
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.community.data.HttpCommunityBoard
import com.example.dailylearn.feature.community.domain.CommunityBoard
import com.example.dailylearn.feature.community.domain.CommunityDeckSummary
import com.example.dailylearn.feature.community.domain.CommunityPage
import com.example.dailylearn.feature.flashcard.data.deckStore
import com.example.dailylearn.ui.theme.DailyLearnTheme
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class CommunityDeckAcceptanceTest {
    @get:Rule val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun publishesOnlyTheReviewedSnapshotAndReaderPreviewsAndAddsIt() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("communityBoardAcceptance") == "true")
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val services = AccountServices.get(context)
        val auth = services.firebaseAuth
        val store = deckStore(context)
        val key = UUID.randomUUID().toString()
        val emails = mutableListOf<String>()
        fun register(role: String) = runBlocking {
            val email = "$role-$key@example.invalid"
            val user = requireNotNull(auth.createUserWithEmailAndPassword(email, key).await().user)
            emails += email
            StudySession(user.uid, role, "decks-$key", "Calculus")
        }
        fun board(session: StudySession) = HttpCommunityBoard(documentBackendUrl(), true, session) {
            check(auth.currentUser?.uid == session.userId)
            requireNotNull(services.auth.idToken())
        }

        val reader = mutableStateOf<StudySession?>(null)
        val selectedId = mutableStateOf<String?>(null)
        var openedPractice = false
        try {
            val author = register("author")
            val publisher = board(author)
            val originalTitle = "Draft deck $key"
            val title = "Reviewed deck $key"
            val topic = "Giải tích"
            val question = "Đạo hàm của x²?"
            val original = runBlocking {
                publisher.acceptTerms(publisher.terms().version)
                store.saveDeck(author, null, originalTitle, topic).also { deckId ->
                    store.saveCard(author, deckId, null, question, "2x")
                    store.saveCard(author, deckId, null, "Đạo hàm của x³?", "3x²")
                }
            }
            val authorDecks = CommunityDecks(store, author)
            val restoration = StateRestorationTester(compose)
            restoration.setContent {
                DailyLearnTheme {
                    val activeReader = reader.value
                    if (activeReader == null) {
                        CommunityPublishDeckScreen(publisher, original, authorDecks::read, {}, {})
                    } else {
                        val receiver = androidx.compose.runtime.remember(activeReader) { board(activeReader) }
                        val importer = androidx.compose.runtime.remember(activeReader) { CommunityDecks(store, activeReader) }
                        val id = selectedId.value
                        if (id == null) CommunityDeckLibrary(receiver, { selectedId.value = it }, {})
                        else CommunitySaveDeckScreen(receiver, id, importer::importDeck, { openedPractice = true }, {})
                    }
                }
            }

            awaitText(originalTitle)
            click(R.string.community_deck_publish)
            awaitText(label(R.string.community_deck_confirm))
            assertTrue(runBlocking { publisher.decks().items.none { it.title == originalTitle } })
            runBlocking { store.saveDeck(author, original, title, topic) }
            restoration.emulateSavedInstanceStateRestore()
            awaitText(title)
            compose.onNodeWithText(label(R.string.community_deck_confirm)).assertDoesNotExist()

            val reviewed = runBlocking { authorDecks.read(original) }
            click(R.string.community_deck_publish)
            click(R.string.community_cancel)
            assertTrue(runBlocking { publisher.decks().items.none { it.title == title } })
            click(R.string.community_deck_publish)
            click(R.string.community_confirm)
            awaitText(label(R.string.community_deck_published))
            val published = runBlocking {
                val summary = publisher.decks().items.single { it.title == title }
                assertEquals(reviewed.cards.size, summary.count)
                publisher.deck(summary.id)
            }
            assertEquals(reviewed, published.content)
            runBlocking {
                store.saveDeck(author, original, "Changed after publishing", topic)
                store.remove(author, original)
            }

            val receiverSession = register("reader")
            val existingDeckIds = runBlocking { store.decks(receiverSession).map { it.id }.toSet() }
            compose.runOnIdle { reader.value = receiverSession }
            awaitText(title)
            val preview = hasText(label(R.string.community_deck_preview)) and hasClickAction() and
                hasAnySibling(hasText(title))
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(preview)
            compose.onNode(preview).performClick()
            awaitText(context.getString(R.string.community_deck_snapshot_version, published.version))
            awaitText(question)
            awaitText("2x")
            assertEquals(existingDeckIds, runBlocking { store.decks(receiverSession).map { it.id }.toSet() })
            click(R.string.community_deck_add)
            awaitText(label(R.string.community_deck_added))
            val imported = runBlocking { store.decks(receiverSession).single { it.id !in existingDeckIds } }
            assertNotEquals(original, imported.id)
            assertEquals(title, imported.title)
            assertEquals(reviewed.cards.map { it.question to it.answer }, imported.cards.map { it.question to it.answer })
            click(R.string.community_deck_practice)
            assertTrue(compose.runOnIdle { openedPractice })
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
    fun libraryShowsLoadingAndRetriesToAnEmptyState() {
        val requested = CompletableDeferred<Unit>()
        val response = CompletableDeferred<Unit>()
        val unused = HttpCommunityBoard("", false, StudySession("test", "", "workspace", "")) {
            error("This test does not contact the backend")
        }
        val board = object : CommunityBoard by unused {
            override suspend fun decks(before: String?): CommunityPage<CommunityDeckSummary> {
                if (requested.complete(Unit)) {
                    response.await()
                    throw StudyDataException(ErrorCode.OFFLINE)
                }
                return CommunityPage(emptyList(), null)
            }
        }
        compose.setContent { DailyLearnTheme { CommunityDeckLibrary(board, {}, {}) } }
        val progress = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)
        compose.waitUntil(10_000) {
            requested.isCompleted && compose.onAllNodes(progress).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(progress).assertIsDisplayed()
        response.complete(Unit)
        awaitText(label(R.string.community_retry))
        click(R.string.community_retry)
        awaitText(label(R.string.community_deck_empty))
        compose.onNodeWithText(label(R.string.community_retry)).assertDoesNotExist()
    }

    private fun label(id: Int) = context.getString(id)

    private fun awaitText(text: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    private fun click(id: Int) {
        val button = hasText(label(id)) and hasClickAction()
        compose.waitUntil(10_000) { compose.onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(button).performClick()
    }
}
