package com.example.dailylearn.feature.account

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.MainActivity
import com.example.dailylearn.R
import java.util.UUID
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/**
 * F01–F04 acceptance on the Firebase Emulator Suite. Run with `-PfirebaseAuth=true` while
 * `firebase emulators:start --project demo-dailylearn --only auth,firestore,storage` is running.
 */
class FirebaseAccountFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null
    private val pdf by lazy { samplePdf("dao-ham-${UUID.randomUUID().toString().take(6)}.pdf") }

    private fun start() {
        AccountServices.get(testContext).auth.signOut()
        Intents.init()
        Intents.intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
            .respondWith(ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(pdf))))
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun stop() {
        val opened = scenario ?: return
        opened.close()
        Intents.release()
        pdf.delete()
        AccountServices.get(testContext).auth.signOut()
    }

    private fun label(id: Int, vararg args: Any) = testContext.getString(id, *args)

    private fun await(text: String, timeoutMillis: Long = 30_000): SemanticsNodeInteraction {
        compose.waitUntil(timeoutMillis) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        return compose.onAllNodesWithText(text).onFirst()
    }

    private fun click(text: String, timeoutMillis: Long = 30_000) {
        val matcher = hasText(text) and hasClickAction()
        compose.waitUntil(timeoutMillis) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(matcher).onFirst().scrollIntoView().performClick()
    }

    private fun awaitHome(name: String, workspace: String) {
        await(label(R.string.home_greeting, name))
        await(workspace)
    }

    private fun openProfileFromHome() {
        val profile = hasContentDescription(label(R.string.library_profile)) and hasClickAction()
        compose.waitUntil(30_000) { compose.onAllNodes(profile).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(profile).performClick()
    }

    private fun register(name: String, email: String) {
        click(label(R.string.account_go_register))
        compose.onNodeWithText(label(R.string.account_display_name)).performTextInput(name)
        compose.onNodeWithText(label(R.string.account_email)).performTextReplacement(email)
        compose.onNodeWithText(label(R.string.account_password)).performTextInput("hocbai2026")
        compose.onNodeWithText(label(R.string.account_confirm_password)).performTextInput("hocbai2026")
        click(label(R.string.account_register))
    }

    private fun SemanticsNodeInteraction.scrollIntoView() = apply {
        if (compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty()) {
            runCatching { performScrollTo() }
        }
    }

    @Test
    fun registersSignsInAgainAndSwitchesWorkspaceIndependentlyOfUpload() {
        assumeTrue(BuildConfig.FIREBASE_AUTH && FirebaseEnvironment.usesEmulator)
        start()
        val suffix = UUID.randomUUID().toString().take(8)
        val name = "DailyLearn QA $suffix"
        val email = "qa-$suffix@example.test"
        val workspace = "QA workspace $suffix"
        register(name, email)
        awaitHome(name, "Ôn Toán")

        openProfileFromHome()
        click(label(R.string.profile_workspace_create))
        compose.onAllNodes(hasText(label(R.string.profile_workspace_name)))[0].performTextInput(workspace)
        click(label(R.string.account_save))
        click(label(R.string.profile_workspace_switch))
        awaitHome(name, workspace)

        openProfileFromHome()
        click(label(R.string.account_sign_out))
        await(label(R.string.account_go_register))
        compose.onNodeWithText(label(R.string.account_email)).performTextReplacement(email)
        compose.onNodeWithText(label(R.string.account_password)).performTextInput("hocbai2026")
        click(label(R.string.account_sign_in))
        awaitHome(name, workspace)
    }

    @Test
    fun registersUploadsReadsAndIsolatesAccountsAndWorkspaces() {
        assumeTrue(BuildConfig.FIREBASE_AUTH && FirebaseEnvironment.usesEmulator)
        start()
        val email = "huy-${UUID.randomUUID().toString().take(8)}@example.com"
        register("Bảo Huy", email)
        awaitHome("Bảo Huy", "Ôn Toán")

        // F04: upload into the account's library and wait for the background upload to finish.
        click(label(R.string.nav_files))
        click(label(R.string.library_upload))
        await(pdf.name)
        compose.waitUntil(60_000) {
            compose.onAllNodesWithText(label(R.string.library_status_queued)).fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodesWithText(label(R.string.library_status_uploading)).fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodes(hasText(label(R.string.library_download_offline))).fetchSemanticsNodes().isNotEmpty()
        }

        // F02: open the uploaded copy from Storage and turn the page.
        click(label(R.string.library_open))
        val firstPage = label(R.string.reader_page_of, 1, 2)
        compose.waitUntil(30_000) { compose.onAllNodesWithContentDescription(firstPage).fetchSemanticsNodes().isNotEmpty() }
        click(label(R.string.reader_next))
        val secondPage = label(R.string.reader_page_of, 2, 2)
        compose.waitUntil(30_000) { compose.onAllNodesWithContentDescription(secondPage).fetchSemanticsNodes().isNotEmpty() }
        click(label(R.string.back))

        // F04: trash and restore.
        click(label(R.string.library_delete))
        click(label(R.string.library_filter_trash))
        await(pdf.name)
        click(label(R.string.library_restore))
        click(label(R.string.library_filter_all))
        await(pdf.name)

        // F03: a new workspace starts empty; switching back shows the document again.
        click(label(R.string.library_profile))
        click(label(R.string.profile_workspace_create))
        compose.onAllNodes(hasText(label(R.string.profile_workspace_name)))[0].performTextInput("Vật lý")
        click(label(R.string.account_save))
        click(label(R.string.profile_workspace_switch))
        awaitHome("Bảo Huy", "Vật lý")
        click(label(R.string.nav_files))
        await(label(R.string.library_empty))
        click(label(R.string.library_profile))
        click(label(R.string.profile_workspace_switch))
        awaitHome("Bảo Huy", "Ôn Toán")
        click(label(R.string.nav_files))
        await(pdf.name)

        // F01: sign out, then a second account cannot see the first account's library.
        click(label(R.string.library_profile))
        click(label(R.string.account_sign_out))
        await(label(R.string.account_go_register))
        register("Bình", "binh-${UUID.randomUUID().toString().take(8)}@example.com")
        awaitHome("Bình", "Ôn Toán")
        click(label(R.string.nav_files))
        await(label(R.string.library_empty))
        click(label(R.string.library_profile))
        click(label(R.string.account_sign_out))

        // Sign back in as the first account.
        await(label(R.string.account_go_register))
        compose.onNodeWithText(label(R.string.account_email)).performTextReplacement(email)
        compose.onNodeWithText(label(R.string.account_password)).performTextInput("hocbai2026")
        click(label(R.string.account_sign_in))
        awaitHome("Bảo Huy", "Ôn Toán")
        click(label(R.string.nav_files))
        await(pdf.name)
    }
}
