package com.example.dailylearn

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.junit.Rule
import org.junit.Test

class KnowledgeCollectionFlowTest {
    @get:Rule val app = createEmptyComposeRule()

    @Test
    fun saveEditReopenAndDeleteSourceNote() {
        val title = "Study note ${UUID.randomUUID().toString().take(8)}"
        val revised = "$title revised"
        ActivityScenario.launch(MainActivity::class.java).use {
            click(R.string.feature_knowledge)
            click(R.string.search)
            clickWithin(R.string.collection_add, "Quy tắc lũy thừa: d/dx(x^n) = n*x^(n-1).")
            awaitInput(R.string.collection_note).performTextReplacement(title)
            click(R.string.collection_save)
            click(R.string.collection_title)
            awaitNode(hasText(title)).performScrollTo().assertIsDisplayed()
            clickWithin(R.string.collection_edit, title)
            awaitInput(R.string.collection_note).performTextReplacement(revised)
            click(R.string.collection_save)
            awaitNode(hasText(revised)).performScrollTo().assertIsDisplayed()
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            click(R.string.feature_knowledge)
            click(R.string.collection_title)
            awaitNode(hasText(revised)).performScrollTo().assertIsDisplayed()
            clickWithin(R.string.open_source_page, revised, 2)
            val page = label(R.string.source_page, 2)
            app.waitUntil(20_000) {
                app.onAllNodes(androidx.compose.ui.test.hasContentDescription(page)).fetchSemanticsNodes().isNotEmpty()
            }
            click(R.string.back)
            awaitNode(hasText(revised)).performScrollTo().assertIsDisplayed()
            clickWithin(R.string.collection_delete, revised)
            app.waitUntil(15_000) { app.onAllNodes(hasText(revised)).fetchSemanticsNodes().isEmpty() }
        }
    }

    @Test
    fun saveNotesFromReaderSolverAndChat() {
        val suffix = UUID.randomUUID().toString().take(8)
        ActivityScenario.launch(MainActivity::class.java).use {
            click(R.string.feature_account)
            clickWithin(R.string.open_pdf, "derivatives.pdf")
            click(R.string.collection_add)
            awaitInput(R.string.collection_note).performTextReplacement("Reader $suffix")
            click(R.string.collection_save)
            click(R.string.back)
            click(R.string.back)

            click(R.string.feature_assessment)
            click(R.string.solve_exercise)
            click(R.string.collection_add)
            awaitInput(R.string.collection_note).performTextReplacement("Solver $suffix")
            click(R.string.collection_save)
            click(R.string.back)

            click(R.string.feature_assistant)
            click(R.string.chat_send)
            click(R.string.collection_add)
            awaitInput(R.string.collection_note).performTextReplacement("Chat $suffix")
            click(R.string.collection_save)
            click(R.string.back)

            click(R.string.feature_knowledge)
            click(R.string.collection_title)
            listOf("Reader $suffix", "Solver $suffix", "Chat $suffix").forEach { text ->
                awaitNode(hasText(text)).performScrollTo().assertIsDisplayed()
            }
        }
    }

    @Test
    fun bookmarkReaderPageAndFindItBySource() {
        ActivityScenario.launch(MainActivity::class.java).use {
            click(R.string.feature_account)
            clickWithin(R.string.open_pdf, "derivatives.pdf")
            click(R.string.collection_add)
            click(R.string.collection_save)
            click(R.string.back)
            click(R.string.back)

            click(R.string.feature_knowledge)
            click(R.string.collection_title)
            click(R.string.collection_bookmarks)
            val search = awaitInput(R.string.collection_search).performScrollTo()
            search.performTextReplacement("missing-source.pdf")
            awaitText(R.string.collection_no_matches).performScrollTo().assertIsDisplayed()
            search.performTextReplacement("DERIVATIVES.PDF")
            val source = label(R.string.collection_source, "derivatives.pdf", 1, 1)
            val results = app.onAllNodes(hasText(source))
            app.waitUntil(20_000) { results.fetchSemanticsNodes().isNotEmpty() }
            results[0].performScrollTo().assertIsDisplayed()
        }
    }

    private fun click(resource: Int, vararg args: Any) {
        val node = awaitNode(hasText(label(resource, *args)) and hasClickAction())
        if (resource != R.string.collection_save && resource != R.string.back) node.performScrollTo()
        node.performClick()
    }

    private fun clickWithin(resource: Int, note: String, vararg args: Any) {
        awaitNode(
            hasText(label(resource, *args)) and hasClickAction() and hasAnySibling(hasText(note))
        ).performScrollTo().performClick()
    }

    private fun awaitText(resource: Int) = awaitNode(hasText(label(resource)))

    private fun awaitInput(resource: Int) = awaitNode(hasText(label(resource)) and hasSetTextAction())

    private fun awaitNode(matcher: SemanticsMatcher) = app.onNode(matcher).also {
        app.waitUntil(20_000) { app.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun label(resource: Int, vararg args: Any): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resource, *args)
}
