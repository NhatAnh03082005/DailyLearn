package com.example.dailylearn.feature.groupchat

import androidx.compose.ui.test.hasText
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.MainActivity
import com.example.dailylearn.R
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import com.google.firebase.auth.userProfileChangeRequest
import java.util.UUID
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class GroupChatNavigationTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun signedInUserOpensChatCreatesRoomAndSendsText() = runBlocking<Unit> {
        assumeTrue(BuildConfig.FIREBASE_AUTH && FirebaseEnvironment.usesEmulator)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val auth = FirebaseEnvironment.auth(context)
        val suffix = UUID.randomUUID().toString()
        val password = "password-$suffix"
        val bob = requireNotNull(auth.createUserWithEmailAndPassword("ui-bob-$suffix@example.invalid", password).await().user)
        val bobId = bob.uid
        val alice = requireNotNull(auth.createUserWithEmailAndPassword("ui-alice-$suffix@example.invalid", password).await().user)
        alice.updateProfile(userProfileChangeRequest { displayName = "Alice" }).await()
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                val entry = context.getString(R.string.groupchat_title)
                compose.waitUntil(30_000) { compose.onAllNodes(hasText(entry)).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText(entry).performScrollTo().performClick()
                val create = context.getString(R.string.groupchat_create)
                compose.waitUntil(20_000) { compose.onAllNodes(hasText(create)).fetchSemanticsNodes().isNotEmpty() }
                File(context.getExternalFilesDir(null), "group-chat-list-test.png").outputStream().use { output ->
                    compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output)
                }
                compose.onNodeWithText(create).performClick()
                compose.onNodeWithText(context.getString(R.string.groupchat_room_name)).performTextInput("Real Firebase chat")
                compose.onNodeWithText(context.getString(R.string.groupchat_member_ids)).performTextInput(bobId)
                compose.onNodeWithText(context.getString(R.string.groupchat_confirm_create)).performClick()
                val hint = context.getString(R.string.groupchat_message_hint)
                compose.waitUntil(20_000) { compose.onAllNodes(hasText(hint)).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText(hint).performTextInput("Hello from the app")
                compose.onNodeWithText(context.getString(R.string.groupchat_send)).performClick()
                compose.waitUntil(20_000) { compose.onAllNodes(hasText(context.getString(R.string.groupchat_you))).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText("Hello from the app").assertExists()
                File(context.getExternalFilesDir(null), "group-chat-test.png").outputStream().use { output ->
                    compose.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, output)
                }
            }
        } finally {
            auth.signOut()
        }
    }
}
