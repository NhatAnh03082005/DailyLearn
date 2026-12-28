package com.example.dailylearn.feature.assessment

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.R
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.AccountServices
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.ui.theme.DailyLearnTheme
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class LiveSolveScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun requestsHintThenSolvesSyntheticExerciseWithRealProvider() {
        val instrument = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveSolveAcceptance") == "true")
        assumeTrue(FirebaseEnvironment.usesEmulator)
        val context = instrument.targetContext
        val services = AccountServices.get(context)
        val auth = services.firebaseAuth
        val testId = UUID.randomUUID().toString()
        val user = runBlocking {
            requireNotNull(auth.createUserWithEmailAndPassword("$testId@example.invalid", testId).await().user)
        }
        val workspace = StudySession(user.uid, "Synthetic learner", "math-acceptance", "Math")
        val ref = services.paths.workspace(user.uid, workspace.workspaceId)
        try {
            runBlocking { ref.set(mapOf("name" to workspace.workspaceName)).await() }
            val session = FirebaseAssessmentSession(
                { workspace.takeIf { auth.currentUser?.uid == user.uid } },
                { uid -> auth.currentUser?.takeIf { it.uid == uid }?.getIdToken(false)?.await()?.token },
            )
            compose.setContent {
                DailyLearnTheme {
                    AuthenticatedAssessmentScreen(
                        workspace, emptyList(), "http://127.0.0.1:8082", session,
                        eventSink = null, onOpenCitation = {}, onBack = {}, allowEmulatorHttp = true,
                        question = "Tính căn bậc hai số học của 81. Hãy dùng ký hiệu căn trong lời giải.",
                    )
                }
            }
            compose.onNodeWithText(context.getString(R.string.assessment_hint_request)).performScrollTo().performClick()
            val hint = context.getString(R.string.assessment_hint_title)
            compose.waitUntil(45_000) { compose.onAllNodes(hasText(hint)).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(hint).performScrollTo().assertIsDisplayed()
            val answerLabel = context.getString(R.string.exercise_answer, "").trim()
            val equation = hasText(answerLabel, substring = true) and hasText("9", substring = true)
            check(compose.onAllNodes(equation).fetchSemanticsNodes().isEmpty())
            compose.onNodeWithText(context.getString(R.string.assessment_show_solution)).performScrollTo().performClick()
            compose.waitUntil(45_000) { compose.onAllNodes(equation).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(equation).performScrollTo().assertIsDisplayed()
        } finally {
            runBlocking {
                ref.delete().await()
                user.delete().await()
                auth.signOut()
            }
        }
    }
}
