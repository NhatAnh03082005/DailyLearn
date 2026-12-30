package com.example.dailylearn.feature.journey

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.rule.GrantPermissionRule
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.di.FlameReminderWorker
import com.example.dailylearn.feature.journey.data.FlameReminderStore
import com.example.dailylearn.feature.journey.data.FlameReminders
import com.example.dailylearn.feature.journey.data.RecordedActivity
import com.example.dailylearn.feature.journey.data.StudyJourneyDatabase
import com.example.dailylearn.feature.journey.domain.FlameReminderSettings
import java.util.Calendar
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.Assume.assumeFalse

class FlameReminderIntegrationTest {
    @get:Rule val permission = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val notifications get() = context.getSystemService(NotificationManager::class.java)
    private fun time(hour: Int, minute: Int) = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 12, hour, minute, 0); set(Calendar.MILLISECOND, 0)
    }

    @Test fun checksTimeSessionAndDeduplicatesNotification() = runBlocking<Unit> {
        val store = FlameReminderStore(context)
        val original = store.activeUser()
        val user = UUID.randomUUID().toString()
        try {
            notifications.cancel(40103)
            store.activate(user)
            store.update(user, FlameReminderSettings(true, 20, 0))
            FlameReminders.check(context, { true }, { time(19, 59) })
            assertNull(notifications.activeNotifications.firstOrNull { it.id == 40103 })
            FlameReminders.check(context, { false }, { time(20, 1) })
            assertNull(notifications.activeNotifications.firstOrNull { it.id == 40103 })
            FlameReminders.check(context, { true }, { time(20, 1) })
            assertNotNull(notifications.activeNotifications.firstOrNull { it.id == 40103 })
            notifications.cancel(40103)
            FlameReminders.check(context, { true }, { time(21, 1) })
            assertNull(notifications.activeNotifications.firstOrNull { it.id == 40103 })
        } finally { notifications.cancel(40103); store.activate(original) }
    }

    @Test fun completedDaySuppressesNotificationAndProfilesStaySeparate() = runBlocking<Unit> {
        val store = FlameReminderStore(context)
        val original = store.activeUser()
        val user = UUID.randomUUID().toString()
        val other = UUID.randomUUID().toString()
        try {
            notifications.cancel(40103)
            store.activate(user)
            store.update(user, FlameReminderSettings(true, 20, 0))
            StudyJourneyDatabase.get(context).journey().record(
                RecordedActivity(user, "event", "course", "attempt", "QUIZ_SUBMISSION", "2026-12-12",
                    "Asia/Ho_Chi_Minh", "2026-12-12T05:00:00.000Z", "Practice"), {},
            )
            FlameReminders.check(context, { true }, { time(20, 1) })
            assertNull(notifications.activeNotifications.firstOrNull { it.id == 40103 })
            store.activate(other)
            assertEquals(FlameReminderSettings(), store.settings(other))
            assertFalse(store.postIfCurrent(user, FlameReminderSettings(true, 20, 0), "2026-12-12") { true })
            store.activate(user)
            assertTrue(store.settings(user).enabled)
        } finally { notifications.cancel(40103); store.activate(original) }
    }

    @Test fun doesNotSendYesterdayReminderAfterMidnight() = runBlocking<Unit> {
        val store = FlameReminderStore(context)
        val original = store.activeUser()
        val user = UUID.randomUUID().toString()
        try {
            notifications.cancel(40103)
            store.activate(user)
            store.update(user, FlameReminderSettings(true, 20, 0))
            var calls = 0
            FlameReminders.check(context, { true }) {
                if (calls++ == 0) time(23, 59) else time(0, 0).apply { add(Calendar.DAY_OF_MONTH, 1) }
            }
            assertNull(notifications.activeNotifications.firstOrNull { it.id == 40103 })
        } finally { notifications.cancel(40103); store.activate(original) }
    }

    @Test fun sessionChangeImmediatelyBeforePostingDoesNotSendOrClaimDay() = runBlocking<Unit> {
        val store = FlameReminderStore(context)
        val original = store.activeUser()
        val user = UUID.randomUUID().toString()
        try {
            notifications.cancel(40103)
            store.activate(user)
            store.update(user, FlameReminderSettings(true, 20, 0))
            var calls = 0
            FlameReminders.check(context, { ++calls < 3 }, { time(20, 1) })
            assertNull(notifications.activeNotifications.firstOrNull { it.id == 40103 })
            assertFalse(store.sentToday(user, "2026-12-12"))
        } finally { notifications.cancel(40103); store.activate(original) }
    }

    @Test fun workerReadsSavedProfileAndPostsAtMostOnce() = runBlocking<Unit> {
        assumeFalse(BuildConfig.FIREBASE_AUTH)
        val store = FlameReminderStore(context)
        val original = store.activeUser()
        val user = UUID.randomUUID().toString()
        try {
            notifications.cancel(40103)
            store.activate(user)
            store.update(user, FlameReminderSettings(true, 0, 0))
            val worker = TestListenableWorkerBuilder<FlameReminderWorker>(context).build()
            assertEquals(ListenableWorker.Result.success(), worker.doWork())
            assertNotNull(notifications.activeNotifications.firstOrNull { it.id == 40103 })
            notifications.cancel(40103)
            assertEquals(ListenableWorker.Result.success(), worker.doWork())
            assertNull(notifications.activeNotifications.firstOrNull { it.id == 40103 })
        } finally { notifications.cancel(40103); store.activate(original) }
    }

    @Test fun movingBackToAPreviouslyNotifiedDateDoesNotSendAgain() {
        val store = FlameReminderStore(context)
        val original = store.activeUser()
        val user = UUID.randomUUID().toString()
        val settings = FlameReminderSettings(true, 20, 0)
        try {
            store.activate(user)
            store.update(user, settings)
            assertTrue(store.postIfCurrent(user, settings, "2026-12-12") { true })
            assertTrue(store.postIfCurrent(user, settings, "2026-12-13") { true })
            assertFalse(store.postIfCurrent(user, settings, "2026-12-12") { true })
        } finally { store.activate(original) }
    }
}
