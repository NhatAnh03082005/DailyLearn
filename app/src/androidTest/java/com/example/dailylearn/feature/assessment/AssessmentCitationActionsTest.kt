package com.example.dailylearn.feature.assessment

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.dailylearn.R
import com.example.dailylearn.core.data.AiGateway
import com.example.dailylearn.core.data.ChatRequest
import com.example.dailylearn.core.data.Solution
import com.example.dailylearn.core.data.SolveRequest
import com.example.dailylearn.core.model.Citation
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AssessmentCitationActionsTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun existingGatewayCallerCanOpenAndSaveTheSameCitation() {
        val source = Citation("pdf", 1, 2, "chunk", "Power rule")
        val gateway = object : AiGateway {
            override suspend fun solve(request: SolveRequest) = Solution(listOf("Use the power rule"), "2x", listOf(source))
            override fun chat(request: ChatRequest) = emptyFlow<com.example.dailylearn.core.data.ChatEvent>()
        }
        val opened = mutableListOf<Citation>()
        val saved = mutableListOf<Citation>()
        ui.setContent {
            AssessmentScreen(gateway, SolveRequest("math", listOf("pdf"), "Derivative of x²?"),
                { opened += it }, {}, { saved += it })
        }
        ui.onNodeWithText(ui.activity.getString(R.string.solve_exercise)).performClick()
        ui.onNodeWithText(ui.activity.getString(R.string.open_source_page, 2)).performClick()
        ui.onNodeWithText(ui.activity.getString(R.string.assessment_save_source)).performClick()
        ui.runOnIdle {
            assertEquals(listOf(source), opened)
            assertEquals(listOf(source), saved)
        }
    }
}
