package com.example.dailylearn.feature.journey

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.MainActivity
import com.example.dailylearn.R
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test

class StarJourneyNavigationTest {
    @get:Rule val app = createEmptyComposeRule()

    @Test fun homeOpensStarJourneyAndSurvivesRecreation() {
        assumeFalse(BuildConfig.FIREBASE_AUTH)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val destination = context.getString(R.string.star_title)
            app.waitUntil(20_000) { app.onAllNodes(hasText(destination)).fetchSemanticsNodes().isNotEmpty() }
            app.onNodeWithText(destination).performScrollTo().performClick()
            val heading = context.getString(R.string.star_map_title)
            app.waitUntil(15_000) { app.onAllNodes(hasText(heading)).fetchSemanticsNodes().isNotEmpty() }
            scenario.recreate()
            app.waitUntil(15_000) { app.onAllNodes(hasText(heading)).fetchSemanticsNodes().isNotEmpty() }
            app.onNodeWithText(heading).performScrollTo().assertExists()
        }
    }
}
