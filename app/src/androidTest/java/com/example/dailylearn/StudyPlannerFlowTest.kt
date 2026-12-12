package com.example.dailylearn

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.text.DateFormat
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID
import org.junit.Rule
import org.junit.Test

class StudyPlannerFlowTest {
    @get:Rule
    val app = createEmptyComposeRule()

    @Test
    fun datedTaskStaysCompleteAfterClosingAndRelaunching() {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        val utc = TimeZone.getTimeZone("UTC")
        val displayedMonth = Calendar.getInstance()
        val date = Calendar.getInstance(utc).apply {
            clear()
            set(displayedMonth.get(Calendar.YEAR), displayedMonth.get(Calendar.MONTH), 15)
        }.time
        val locale = resources.configuration.locales[0]
        val dateLabel = DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
            .apply { timeZone = utc }
            .format(date)
        val calendarDay = android.icu.text.DateFormat.getInstanceForSkeleton("yMMMMEEEEd", locale)
            .apply { timeZone = android.icu.util.TimeZone.getTimeZone("UTC") }
            .format(date)
        val later = Calendar.getInstance(utc).apply { time = date; set(Calendar.DAY_OF_MONTH, 20) }.time
        val rescheduled = Calendar.getInstance(utc).apply { time = date; set(Calendar.DAY_OF_MONTH, 16) }.time
        val verboseFormat = android.icu.text.DateFormat.getInstanceForSkeleton("yMMMMEEEEd", locale)
            .apply { timeZone = android.icu.util.TimeZone.getTimeZone("UTC") }
        val updatedLabel = DateFormat.getDateInstance(DateFormat.MEDIUM, locale)
            .apply { timeZone = utc }.format(rescheduled)
        val title = "Review derivatives ${UUID.randomUUID().toString().take(8)}"
        val completedTask = hasText(title) and hasText(updatedLabel) and hasText(label(R.string.planner_completed))

        ActivityScenario.launch(MainActivity::class.java).use {
            openPlanner()
            awaitText(label(R.string.planner_task_title)).performTextReplacement(title)
            awaitText(label(R.string.planner_add_task)).assertIsNotEnabled()
            awaitText(label(R.string.planner_choose_date)).performClick()
            awaitNode(hasText(calendarDay, substring = true) and hasClickAction()).performClick()
            awaitText(label(R.string.planner_confirm_date)).performClick()
            awaitNode(hasText(dateLabel) and hasClickAction()).assertIsDisplayed()
            awaitText(label(R.string.planner_priority_high)).performScrollTo().performClick()
            awaitText(label(R.string.planner_duration)).performScrollTo().performTextReplacement("45")
            awaitText(label(R.string.planner_choose_deadline)).performScrollTo().performClick()
            awaitNode(hasText(verboseFormat.format(later), substring = true) and hasClickAction()).performClick()
            awaitText(label(R.string.planner_confirm_date)).performClick()
            awaitText(label(R.string.planner_add_task)).performScrollTo().performClick()

            awaitNode(hasText(title) and hasText(dateLabel)).performScrollTo().assertIsDisplayed()
            app.onNodeWithContentDescription(label(R.string.planner_reschedule_description, title))
                .performScrollTo().performClick()
            awaitNode(hasText(verboseFormat.format(rescheduled), substring = true) and hasClickAction()).performClick()
            awaitText(label(R.string.planner_confirm_date)).performClick()
            awaitNode(hasText(title) and hasText(updatedLabel)).performScrollTo().assertIsDisplayed()
            awaitNode(hasText(title) and hasText(label(R.string.planner_task_details, label(R.string.planner_priority_high), 45)))
                .performScrollTo().assertIsDisplayed()
            awaitText(label(R.string.planner_month)).performScrollTo().performClick()
            awaitNode(hasText(title) and hasText(updatedLabel)).performScrollTo().assertIsDisplayed()
            awaitText(label(R.string.planner_next)).performScrollTo().performClick()
            app.onNode(hasText(title)).assertDoesNotExist()
            awaitText(label(R.string.planner_previous)).performScrollTo().performClick()
            awaitNode(hasText(title) and hasText(updatedLabel)).performScrollTo().assertIsDisplayed()
            awaitText(label(R.string.planner_week)).performScrollTo().performClick()
            awaitNode(hasText(title) and hasText(updatedLabel)).performScrollTo().assertIsDisplayed()
            awaitText(label(R.string.planner_all)).performScrollTo().performClick()
            app.onNodeWithContentDescription(label(R.string.planner_complete_task_description, title))
                .performScrollTo()
                .performClick()
            awaitNode(completedTask).performScrollTo().assertIsDisplayed()
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            openPlanner()
            awaitNode(completedTask).performScrollTo().assertIsDisplayed()
        }
    }

    private fun openPlanner() {
        awaitText(label(R.string.feature_knowledge)).performClick()
        awaitText(label(R.string.planner_title)).performClick()
    }

    private fun awaitText(text: String) = awaitNode(hasText(text))

    private fun awaitNode(matcher: SemanticsMatcher) = app.onNode(matcher).also {
        app.waitUntil(timeoutMillis = 15_000) {
            app.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun label(resource: Int, vararg args: Any): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(resource, *args)
}
