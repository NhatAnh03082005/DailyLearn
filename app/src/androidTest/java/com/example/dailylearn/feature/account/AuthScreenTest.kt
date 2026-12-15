package com.example.dailylearn.feature.account

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.dailylearn.R
import com.example.dailylearn.feature.account.auth.AuthScreen
import com.example.dailylearn.feature.account.auth.AuthViewModel
import com.example.dailylearn.ui.theme.DailyLearnTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class AuthScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val auth = FakeAuthRepository()
    private fun label(id: Int, vararg args: Any) = testContext.getString(id, *args)

    private fun show(sessionExpired: Boolean = false) {
        val model = AuthViewModel(auth, sessionExpired)
        compose.setContent { DailyLearnTheme { AuthScreen(model) } }
    }

    private fun type(field: Int, text: String) = compose.onNodeWithText(label(field)).performTextInput(text)

    // Titles repeat the button labels, so pick the clickable node.
    private fun click(text: String) =
        compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performScrollTo().performClick()

    @Test
    fun registersSignsOutAndSignsBackIn() {
        show()
        click(label(R.string.account_go_register))
        click(label(R.string.account_register))
        compose.onAllNodesWithText(label(R.string.account_field_required)).onFirst().assertExists()
        assertNull(auth.currentUser.value)

        type(R.string.account_display_name, "Bảo Huy")
        type(R.string.account_email, "huy@example.com")
        type(R.string.account_password, "short1")
        type(R.string.account_confirm_password, "short1")
        click(label(R.string.account_register))
        compose.onNodeWithText(label(R.string.account_field_password_short)).assertIsDisplayed()
        assertNull(auth.currentUser.value)

        compose.onNodeWithText(label(R.string.account_password)).performTextInput("23456")
        compose.onNodeWithText(label(R.string.account_confirm_password)).performTextInput("23456")
        click(label(R.string.account_register))
        compose.waitUntil(5_000) { auth.currentUser.value != null }
        assertEquals("Bảo Huy", auth.currentUser.value?.displayName)

        // The form returns to sign-in with the email kept, ready for the next session.
        auth.signOut()
        compose.onNodeWithText("huy@example.com").assertIsDisplayed()
        type(R.string.account_password, "wrong-password1")
        click(label(R.string.account_sign_in))
        compose.onNodeWithText(label(R.string.account_error_credentials)).assertIsDisplayed()
        assertNull(auth.currentUser.value)
    }

    @Test
    fun sendsPasswordResetAndShowsExpiredSession() {
        show(sessionExpired = true)
        compose.onNodeWithText(label(R.string.account_session_expired)).assertIsDisplayed()
        click(label(R.string.account_go_reset))
        type(R.string.account_email, "huy@example.com")
        click(label(R.string.account_send_reset))
        compose.onNodeWithText(label(R.string.account_reset_sent)).assertIsDisplayed()
        assertEquals(listOf("huy@example.com"), auth.resetRequests)
    }
}
