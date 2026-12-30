package com.example.dailylearn.feature.journey

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import com.example.dailylearn.di.FlameReminderWorker
import com.example.dailylearn.feature.journey.data.FlameReminderStore
import com.example.dailylearn.feature.journey.data.FlameReminders
import com.example.dailylearn.feature.journey.domain.FlameReminderSettings
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FlameReminderSchedulingTest {
    @Test fun enablingEnqueuesOnePeriodicJobAndDisablingCancelsIt() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = FlameReminderStore(context)
        val previous = store.activeUser()
        val user = UUID.randomUUID().toString()
        val manager = WorkManager.getInstance(context)
        val name = "daily-flame-reminder"
        try {
            store.activate(user)
            store.update(user, FlameReminderSettings(true, 23, 59))
            FlameReminders.reconcile(context, FlameReminderWorker::class.java)
            FlameReminders.reconcile(context, FlameReminderWorker::class.java)
            repeat(100) {
                if (manager.getWorkInfosForUniqueWork(name).get().any { !it.state.isFinished }) return@repeat
                delay(50)
            }
            assertEquals(1, manager.getWorkInfosForUniqueWork(name).get().count { !it.state.isFinished })
            store.update(user, FlameReminderSettings(false, 23, 59))
            FlameReminders.reconcile(context, FlameReminderWorker::class.java)
            repeat(100) {
                if (manager.getWorkInfosForUniqueWork(name).get().none { !it.state.isFinished }) return@repeat
                delay(50)
            }
            assertTrue(manager.getWorkInfosForUniqueWork(name).get().none { !it.state.isFinished })
        } finally { FlameReminders.activate(context, previous, FlameReminderWorker::class.java) }
    }
}
