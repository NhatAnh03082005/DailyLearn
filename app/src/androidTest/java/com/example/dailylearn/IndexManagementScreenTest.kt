package com.example.dailylearn

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.model.UploadStatus
import com.example.dailylearn.feature.knowledge.IndexManagementScreen
import com.example.dailylearn.ui.theme.DailyLearnTheme
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class IndexManagementScreenTest {
    @get:Rule val app = createComposeRule()

    @Test
    fun filtersFailedDocumentsAndRetriesSelectedIndex() {
        fun document(id: String, status: IndexStatus) = DocumentMetadata(
            id, "workspace", 1, "$id.pdf", "application/pdf", id, 2, UploadStatus.UPLOADED, status,
        )
        val ready = document("ready", IndexStatus.READY)
        val failed = document("failed", IndexStatus.FAILED)
        val status = mutableStateOf(failed)
        val requested = AtomicReference<Pair<String, Boolean>>()
        app.setContent {
            DailyLearnTheme {
                IndexManagementScreen(
                    documents = listOf(ready, status.value), busy = false, error = null,
                    onRefresh = {}, onSetIndexed = { item, indexed ->
                        requested.set(item.documentId to indexed)
                        status.value = item.copy(indexStatus = IndexStatus.READY)
                    },
                    onBack = {},
                )
            }
        }
        val failedLabel = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.index_failed)
        app.onNode(hasText(failedLabel) and hasClickAction()).performClick()
        app.onNodeWithText("failed.pdf").performScrollTo().assertIsDisplayed()
        app.onNodeWithText("ready.pdf").assertDoesNotExist()
        app.onNodeWithText(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.index_rebuild))
            .performScrollTo().performClick()
        assertEquals("failed" to true, requested.get())
        app.onNodeWithText("failed.pdf").assertDoesNotExist()
    }
}
