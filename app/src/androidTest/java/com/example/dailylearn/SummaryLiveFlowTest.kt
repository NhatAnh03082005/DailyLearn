package com.example.dailylearn

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class SummaryLiveFlowTest {
    @get:Rule val app = createEmptyComposeRule()

    @Test
    fun generatedSummaryIsEditableSavedAndOpensTheSource() {
        assumeTrue(BuildConfig.SEMINAR_SEARCH)
        assumeTrue(InstrumentationRegistry.getArguments().getString("f07ModelTest") == "true")
        ActivityScenario.launch(MainActivity::class.java).use {
            click(R.string.feature_knowledge)
            click(R.string.summary_title)
            click(R.string.summary_generate)
            awaitNode(hasText("The power rule differentiates a power.")).performScrollTo().assertIsDisplayed()
            awaitNode(hasText(label(R.string.summary_segment, 1))).performScrollTo()
                .performTextReplacement("Edited derivative summary")
            click(R.string.summary_save_version)
            app.onAllNodesWithText(label(R.string.summary_version_label, "derivatives.pdf", 1, 1)).onFirst()
                .performScrollTo().assertIsDisplayed()
            click(R.string.open_source_page, 2)
            app.waitUntil(20_000) {
                app.onAllNodes(hasContentDescription(label(R.string.source_page, 2))).fetchSemanticsNodes().isNotEmpty()
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            click(R.string.feature_knowledge)
            click(R.string.summary_title)
            app.onAllNodesWithText(label(R.string.summary_version_label, "derivatives.pdf", 1, 1)).onFirst()
                .performScrollTo().performClick()
            awaitNode(hasText("Edited derivative summary")).performScrollTo().assertIsDisplayed()
        }
    }

    private fun click(resource: Int, vararg args: Any) {
        awaitNode(hasText(label(resource, *args)) and hasClickAction()).performScrollTo().performClick()
    }
    private fun awaitNode(matcher: SemanticsMatcher) = app.onNode(matcher).also {
        app.waitUntil(90_000) { app.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun label(resource: Int, vararg args: Any) =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resource, *args)
}
