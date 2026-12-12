package com.example.dailylearn

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.model.Citation
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.feature.knowledge.GeneratedSummary
import com.example.dailylearn.feature.knowledge.SummaryDatabase
import com.example.dailylearn.feature.knowledge.SummaryGateway
import com.example.dailylearn.feature.knowledge.SummaryMaterialKind
import com.example.dailylearn.feature.knowledge.SummaryScreen
import com.example.dailylearn.feature.knowledge.SummarySegment
import com.example.dailylearn.feature.knowledge.SummaryViewModel
import com.example.dailylearn.feature.knowledge.encodeSummaryMaterial
import com.example.dailylearn.ui.theme.DailyLearnTheme
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.json.JSONObject

class SummaryScreenTest {
    @get:Rule val app = createComposeRule()

    @Test
    fun generateEditSaveVersionsAndOpenCitation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "summary-ui-${UUID.randomUUID()}.db"
        val database = Room.databaseBuilder(context, SummaryDatabase::class.java, name).build()
        val citation = Citation("document", 1, 2, "chunk-2", "Evidence on page two")
        val document = DocumentMetadata("document", "space", 1, "sample.pdf", "application/pdf",
            "sample", 2, UploadStatus.UPLOADED, IndexStatus.READY)
        val session = StudySession("student", "Student", "space", "Space")
        val gateway = object : SummaryGateway {
            override suspend fun generate(documentId: String, documentVersion: Int, workspaceId: String,
                length: String, language: String): GeneratedSummary {
                check(documentId == document.documentId && documentVersion == 1 && workspaceId == "space")
                return GeneratedSummary(documentId, documentVersion,
                    listOf(SummarySegment("A generated summary", listOf(citation))))
            }
        }
        val selected = AtomicReference<Citation>()
        val note = AtomicReference<Pair<Citation, String>>()
        val model = SummaryViewModel(gateway, database.summaries(), session)
        try {
            app.setContent {
                DailyLearnTheme {
                    SummaryScreen(model, listOf(document), { selected.set(it) }, { source, text -> note.set(source to text) }, {})
                }
            }
            click(R.string.summary_generate)
            awaitText(R.string.summary_segment, 1).performScrollTo().performTextReplacement("Edited summary")
            click(R.string.open_source_page, 2)
            assertEquals(citation, selected.get())
            click(R.string.summary_to_collection)
            assertEquals(citation to "Edited summary", note.get())
            click(R.string.summary_create_material)
            awaitText(R.string.summary_material_flashcard).assertIsDisplayed()
            awaitNode(hasText(label(R.string.summary_material_answer)) and hasText("Edited summary")).assertIsDisplayed()
            awaitNode(hasText(label(R.string.cancel)) and hasClickAction()).performClick()
            click(R.string.summary_save_version)
            awaitText(R.string.summary_version_label, "sample.pdf", 1, 1).performScrollTo().assertIsDisplayed()
            awaitText(R.string.summary_segment, 1).performScrollTo().performTextReplacement("Second version")
            click(R.string.summary_save_version)
            awaitText(R.string.summary_version_label, "sample.pdf", 1, 2).performScrollTo().assertIsDisplayed()
            click(R.string.summary_version_label, "sample.pdf", 1, 1)
            awaitNode(hasText("Edited summary")).performScrollTo().assertIsDisplayed()
        } finally {
            app.runOnIdle { }
            database.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun materialDraftKeepsTheSelectedKindAndExactSource() {
        val citation = Citation("document", 3, 2, "chunk-2", "Nguồn ở trang hai")
        val draft = JSONObject(encodeSummaryMaterial(
            SummaryMaterialKind.SHORT_ANSWER,
            " Explain the rule. ",
            " Use the edited answer. ",
            SummarySegment("Original summary", listOf(citation)),
        ))
        assertEquals(1, draft.getInt("schemaVersion"))
        assertEquals("SHORT_ANSWER", draft.getString("kind"))
        assertEquals("Explain the rule.", draft.getString("question"))
        assertEquals("Use the edited answer.", draft.getString("answer"))
        val source = draft.getJSONArray("citations").getJSONObject(0)
        assertEquals(citation.documentId, source.getString("documentId"))
        assertEquals(citation.documentVersion, source.getInt("documentVersion"))
        assertEquals(citation.pageNumber, source.getInt("pageNumber"))
        assertEquals(citation.chunkId, source.getString("chunkId"))
        assertEquals(citation.excerpt, source.getString("excerpt"))
    }

    private fun click(resource: Int, vararg args: Any) {
        awaitNode(hasText(label(resource, *args)) and hasClickAction()).performScrollTo().performClick()
    }
    private fun awaitText(resource: Int, vararg args: Any) = awaitNode(hasText(label(resource, *args)))
    private fun awaitNode(matcher: SemanticsMatcher) = app.onNode(matcher).also {
        app.waitUntil(20_000) { app.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun label(resource: Int, vararg args: Any): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resource, *args)
}
