package com.example.dailylearn.di

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.feature.account.session.GuestMode
import com.example.dailylearn.ui.theme.DailyLearnTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** F-TK03: guests use Home, Practice and the sample document without an account. */
class GuestNavigationTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun label(id: Int) = context.getString(id)

    private fun await(id: Int) = compose.waitUntil(20_000) {
        compose.onAllNodesWithText(label(id)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun click(id: Int, scroll: Boolean = false) {
        val matcher = hasText(label(id)) and hasClickAction()
        compose.waitUntil(20_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(matcher).onFirst().apply { if (scroll) performScrollTo() }.performClick()
    }

    @Test fun guestOpensEveryLocalFeatureAndCanSignIn() {
        var signIn = 0
        val session = GuestMode.session("Guest", "Guest")
        compose.setContent { DailyLearnTheme { AppNavigation(session, null, { signIn++ }) } }
        await(R.string.guest_notice)
        assertTrue(compose.onAllNodesWithText(label(R.string.groupchat_title)).fetchSemanticsNodes().isEmpty())

        click(R.string.nav_practice)
        click(R.string.practice_exams, scroll = true)
        compose.waitForIdle()
        Espresso.pressBack()
        await(R.string.practice_heading)

        click(R.string.nav_study_assistant)
        click(R.string.guest_sample_title, scroll = true)
        compose.waitUntil(30_000) { compose.onAllNodesWithText("derivatives.pdf").fetchSemanticsNodes().isNotEmpty() }
        Espresso.pressBack()
        click(R.string.account_sign_in, scroll = true)
        compose.runOnIdle { assertEquals(1, signIn) }
    }
}
