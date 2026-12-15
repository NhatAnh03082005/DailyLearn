package com.example.dailylearn

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Rule
import org.junit.Test

class AssistantFlowTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun configureAssistantProfileAndPersistsAcrossRecreate() {
        click(R.string.feature_assistant)
        click(R.string.assistant_profiles_title)
        awaitText(label(R.string.assistant_profile_name)).scrollIfNeeded().performTextReplacement("Gia sư Đạo hàm")
        click(R.string.assistant_style_step_by_step)
        click(R.string.assistant_profile_save)

        awaitText(label(R.string.assistant_active_badge, "Gia sư Đạo hàm", 1))
            .scrollIfNeeded()
            .assertIsDisplayed()

        app.activityRule.scenario.recreate()
        awaitText(label(R.string.assistant_active_badge, "Gia sư Đạo hàm", 1))
            .scrollIfNeeded()
            .assertIsDisplayed()

        click(R.string.back)
        awaitText(label(R.string.assistant_active_badge, "Gia sư Đạo hàm", 1)).assertIsDisplayed()
    }

    @Test
    fun flashcardReviewUpdatesProgressCounters() {
        click(R.string.feature_assistant)
        click(R.string.assistant_progress_title)
        val beforeCount = awaitCount(R.string.assistant_progress_flashcards_count, 1..50)
        click(R.string.back)
        click(R.string.back)

        click(R.string.feature_flashcard)
        click(R.string.show_answer)
        click(R.string.flashcard_rating_good)
        awaitText(label(R.string.flashcard_review_saved)).scrollIfNeeded().assertIsDisplayed()
        click(R.string.back)

        click(R.string.feature_assistant)
        click(R.string.assistant_progress_title)
        awaitText(label(R.string.assistant_progress_flashcards_count, beforeCount + 1))
            .scrollIfNeeded()
            .assertIsDisplayed()
    }

    @Test
    fun quizSubmissionUpdatesProgressCountersAcrossRestart() {
        click(R.string.feature_assistant)
        click(R.string.assistant_progress_title)
        app.waitUntil(timeoutMillis = 5_000) {
            (0..50).any { count ->
                app.onAllNodesWithText(label(R.string.assistant_progress_quizzes_count, count))
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
        val beforeCount = (0..50).first { count ->
            app.onAllNodesWithText(label(R.string.assistant_progress_quizzes_count, count))
                .fetchSemanticsNodes().isNotEmpty()
        }
        click(R.string.back)
        click(R.string.back)

        click(R.string.feature_assessment)
        click(R.string.assessment_quiz)
        awaitText(label(R.string.assessment_start_quiz))
        val sample = label(R.string.assessment_start_sample_quiz)
        if (app.onAllNodesWithText(sample).fetchSemanticsNodes().isNotEmpty()) {
            awaitText(sample).scrollIfNeeded().performClick()
        } else {
            click(R.string.assessment_start_quiz)
        }
        awaitText("2x").scrollIfNeeded().performClick()
        click(R.string.assessment_quiz_next)
        awaitText("3x").scrollIfNeeded().performClick()
        click(R.string.assessment_quiz_submit)
        awaitText(label(R.string.assessment_quiz_locked)).scrollIfNeeded().assertIsDisplayed()

        click(R.string.back)
        click(R.string.back)
        click(R.string.feature_assistant)
        click(R.string.assistant_progress_title)

        awaitText(label(R.string.assistant_progress_quizzes_count, beforeCount + 1))
            .scrollIfNeeded()
            .assertIsDisplayed()

        app.activityRule.scenario.recreate()
        awaitText(label(R.string.assistant_progress_quizzes_count, beforeCount + 1))
            .scrollIfNeeded()
            .assertIsDisplayed()
    }

    @Test
    fun previewsShowBannerAndKeepActionsDisabled() {
        click(R.string.feature_assistant)
        click(R.string.assistant_quota_title)
        awaitText(label(R.string.assistant_preview_label)).assertIsDisplayed()
        app.onNodeWithText(label(R.string.assistant_quota_upgrade)).scrollIfNeeded().assertIsNotEnabled()
        click(R.string.back)

        click(R.string.assistant_devices_title)
        awaitText(label(R.string.assistant_preview_label)).assertIsDisplayed()
        app.onNodeWithText(label(R.string.assistant_device_revoke)).scrollIfNeeded().assertIsNotEnabled()
    }

    private fun label(resource: Int, vararg args: Any) = app.activity.getString(resource, *args)

    private fun awaitCount(resource: Int, range: IntRange): Int {
        var count: Int? = null
        app.waitUntil(timeoutMillis = 5_000) {
            count = range.firstOrNull { value ->
                app.onAllNodesWithText(label(resource, value)).fetchSemanticsNodes().isNotEmpty()
            }
            count != null
        }
        return checkNotNull(count)
    }

    private fun click(resource: Int, vararg args: Any) =
        awaitText(label(resource, *args)).scrollIfNeeded().performClick()

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.scrollIfNeeded() = apply {
        runCatching { performScrollTo() }
    }

    private fun awaitText(text: String) = app.onNodeWithText(text).also {
        app.waitUntil(timeoutMillis = 5_000) {
            app.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
