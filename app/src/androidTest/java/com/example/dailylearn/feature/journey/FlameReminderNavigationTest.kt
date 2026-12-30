package com.example.dailylearn.feature.journey

import android.content.Intent
import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.MainActivity
import com.example.dailylearn.R
import com.example.dailylearn.feature.journey.data.FlameReminders
import com.example.dailylearn.feature.journey.data.FlameReminderStore
import com.example.dailylearn.feature.journey.domain.FlameReminderSettings
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test

class FlameReminderNavigationTest {
    @get:Rule val app = createEmptyComposeRule()
    @get:Rule val permission = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    @Test fun notificationActionOpensPracticeAndSurvivesRecreation() {
        assumeFalse(BuildConfig.FIREBASE_AUTH)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, MainActivity::class.java).setAction(FlameReminders.OPEN_PRACTICE)
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            val practice = context.getString(R.string.practice_heading)
            app.waitUntil(20_000) { app.onAllNodes(hasText(practice)).fetchSemanticsNodes().isNotEmpty() }
            app.onNodeWithText(practice).performScrollTo().assertExists()
            scenario.recreate()
            app.waitUntil(20_000) { app.onAllNodes(hasText(practice)).fetchSemanticsNodes().isNotEmpty() }
        }
    }

    @Test fun tappingPostedReminderOpensPracticeWhileAppIsRunning() = runBlocking<Unit> {
        assumeFalse(BuildConfig.FIREBASE_AUTH)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = FlameReminderStore(context)
        val user = "demo-student"
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ActivityScenario.launch(MainActivity::class.java).use {
            app.waitUntil(20_000) { store.activeUser() == user }
            val previous = store.settings(user)
            try {
                manager.cancel(40103)
                store.update(user, FlameReminderSettings(true, 20, 0))
                val clock = Calendar.getInstance().apply { set(2035, Calendar.JANUARY, 8, 21, 0, 0) }
                while (store.sentToday(user, String.format(Locale.ROOT, "%04d-%02d-%02d",
                        clock.get(Calendar.YEAR), clock.get(Calendar.MONTH) + 1, clock.get(Calendar.DAY_OF_MONTH)))) {
                    clock.add(Calendar.DAY_OF_MONTH, 1)
                }
                FlameReminders.check(context, { true }) { clock }
                app.waitUntil(10_000) { manager.activeNotifications.any { it.id == 40103 } }
                val notification = manager.activeNotifications.first { it.id == 40103 }.notification
                notification.contentIntent.send()
                val practice = context.getString(R.string.practice_heading)
                app.waitUntil(20_000) { app.onAllNodes(hasText(practice)).fetchSemanticsNodes().isNotEmpty() }
                app.onNodeWithText(practice).performScrollTo().assertExists()
            } finally {
                manager.cancel(40103)
                store.update(user, previous)
            }
        }
    }
}
