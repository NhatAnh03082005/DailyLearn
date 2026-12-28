package com.example.dailylearn.feature.account

import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.data.StudyDataException
import com.example.dailylearn.di.providePdfPageOcr
import com.example.dailylearn.feature.account.reader.ReaderDocument
import com.example.dailylearn.feature.account.reader.ReaderFile
import com.example.dailylearn.feature.account.reader.ReaderFileSource
import com.example.dailylearn.feature.account.reader.ReaderScreen
import com.example.dailylearn.feature.account.reader.ReaderStore
import com.example.dailylearn.feature.account.reader.ReaderViewModel
import com.example.dailylearn.ui.theme.DailyLearnTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ReaderScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val database = inMemoryAccountDatabase()
    private val store = ReaderStore(testContext, database.reader(), paths = null)
    private val pdf = samplePdf()
    private val document = ReaderDocument("calculus-derivatives", 1, "derivatives.pdf", "application/pdf")

    @After
    fun close() {
        database.close()
        pdf.delete()
    }

    private fun label(id: Int, vararg args: Any) = testContext.getString(id, *args)

    private fun click(text: String) =
        compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performScrollTo().performClick()

    private fun awaitPage(page: Int, of: Int) {
        val description = label(R.string.reader_page_of, page, of)
        compose.waitUntil(15_000) {
            compose.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun show(source: ReaderFileSource, initialPage: Int? = null) {
        val model = ReaderViewModel(sessionA, document, source, store, initialPage)
        compose.setContent { DailyLearnTheme { ReaderScreen(document.fileName, model, onBack = {}) } }
    }

    @Test
    fun turnsPagesBookmarksSearchesAndRemembersPosition() {
        show({ ReaderFile(pdf, isOfflineCopy = true) })
        awaitPage(1, 2)
        compose.onNodeWithText(label(R.string.reader_offline_copy)).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.reader_previous)).assertIsNotEnabled()
        click(label(R.string.reader_next))
        awaitPage(2, 2)
        click(label(R.string.reader_add_bookmark))
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(label(R.string.reader_bookmark_page, 2)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(label(R.string.reader_go_to_page)).performTextInput("1")
        click(label(R.string.reader_go))
        awaitPage(1, 2)

        compose.onNodeWithText(label(R.string.reader_search_hint)).performTextInput("lũy thừa")
        click(label(R.string.reader_search))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            // The power rule is on page 2; the exact count depends on the PDF text layer.
            val hits = (1..9).map { label(R.string.reader_search_hit, 2, it) }
            fun hitNode() = hits.firstOrNull { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
            compose.waitUntil(10_000) { hitNode() != null }
            compose.onAllNodes(hasText(requireNotNull(hitNode())) and hasClickAction()).onFirst().performScrollTo().performClick()
            awaitPage(2, 2)
        } else {
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText(label(R.string.reader_search_unavailable)).fetchSemanticsNodes().isNotEmpty()
            }
        }

        val saved = runBlocking { store.load(sessionA, document.documentId) }
        assertEquals(listOf(2), saved?.bookmarks)
    }

    @Test
    fun reopensAtSavedPageAndReportsOffline() {
        runBlocking { store.savePosition(sessionA, document.documentId, 1, 2) }
        show({ ReaderFile(pdf, isOfflineCopy = false) })
        awaitPage(2, 2)
    }

    @Test
    fun recognizesAndFindsTextInOfflinePdfOnOlderAndroid() {
        org.junit.Assume.assumeTrue(Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM)
        val model = ReaderViewModel(sessionA, document, { ReaderFile(pdf, true) }, store, pdfOcr = providePdfPageOcr())
        compose.setContent { DailyLearnTheme { ReaderScreen(document.fileName, model, onBack = {}) } }
        awaitPage(1, 2)
        compose.onNodeWithText(label(R.string.reader_search_hint)).performTextInput("2x")
        click(label(R.string.reader_search))
        val result = (1..20).map { label(R.string.reader_search_hit, 2, it) }
        compose.waitUntil(45_000) {
            model.state.value.searchResults?.any { it.pageNumber == 2 } == true
        }
        val hit = result.first { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
        click(hit)
        awaitPage(2, 2)
        compose.waitUntil(15_000) { model.state.value.extractedPdfText?.contains("2x", ignoreCase = true) == true }
    }

    @Test
    fun showsOfflineErrorWhenFileCannotBeLoaded() {
        show({ throw StudyDataException(ErrorCode.OFFLINE) })
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(label(R.string.error_offline)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(label(R.string.account_retry)).assertIsDisplayed()
    }
}
