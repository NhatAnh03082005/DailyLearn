package com.example.dailylearn

import android.Manifest
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.rule.GrantPermissionRule
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.dailylearn.feature.planner.PlannerCalendar
import com.example.dailylearn.feature.planner.PlannerReminderWorker
import com.example.dailylearn.feature.planner.PlannerReminders
import com.example.dailylearn.feature.planner.StudyPlannerDatabase
import com.example.dailylearn.feature.planner.StudyTask
import android.content.Context
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class PlannerReminderTest {
    @get:Rule
    val permission = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    @Test
    fun notificationRequiresActiveMatchingTaskAndDoesNotRepeat() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dao = StudyPlannerDatabase.get(context).tasks()
        val user = UUID.randomUUID().toString()
        val workspace = "test-workspace"
        val date = PlannerCalendar.today()
        val id = dao.insert(StudyTask(user, workspace, "Private task", date, reminderEnabled = true))
        val notifications = context.getSystemService(NotificationManager::class.java)
        val tag = "planner-reminder-$id"

        suspend fun run(dateValue: Long, userValue: String = user): ListenableWorker.Result {
            val worker = TestListenableWorkerBuilder<PlannerReminderWorker>(context)
                .setInputData(workDataOf(
                    "taskId" to id, "userId" to userValue,
                    "workspaceId" to workspace, "date" to dateValue,
                ))
                .build()
            return worker.doWork()
        }

        try {
            assertEquals(ListenableWorker.Result.success(), run(date, "other-user"))
            assertNull(dao.getTask(id, user, workspace)?.remindedDateUtcMillis)
            assertEquals(ListenableWorker.Result.success(), run(date))
            assertEquals(date, dao.getTask(id, user, workspace)?.remindedDateUtcMillis)
            assertNotNull(notifications.activeNotifications.firstOrNull { it.tag == tag })
            notifications.cancel(tag, 0)
            assertEquals(ListenableWorker.Result.success(), run(date))
            assertNull(notifications.activeNotifications.firstOrNull { it.tag == tag })
            assertEquals(1, dao.reschedule(id, user, workspace, date + 86_400_000))
            assertEquals(ListenableWorker.Result.success(), run(date))
            assertNull(notifications.activeNotifications.firstOrNull { it.tag == tag })
            assertEquals(1, dao.markComplete(id, user, workspace))
            assertEquals(ListenableWorker.Result.success(), run(date + 86_400_000))
            assertNull(notifications.activeNotifications.firstOrNull { it.tag == tag })
        } finally {
            notifications.cancel(tag, 0)
        }
    }

    @Test
    fun futureReminderIsReplacedOnRescheduleAndCancelledOnCompletion() = runBlocking<Unit> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dao = StudyPlannerDatabase.get(context).tasks()
        val user = UUID.randomUUID().toString()
        val workspace = "test-workspace"
        val date = PlannerCalendar.today() + 7 * 86_400_000L
        val id = dao.insert(StudyTask(user, workspace, "Future task", date, reminderEnabled = true))
        val name = "planner-reminder-$id"
        val workManager = WorkManager.getInstance(context)

        suspend fun active(): WorkInfo {
            repeat(100) {
                val pending = workManager.getWorkInfosForUniqueWork(name).get()
                    .firstOrNull { !it.state.isFinished }
                if (pending != null) return pending
                delay(50)
            }
            error("Reminder was not enqueued")
        }

        try {
            PlannerReminders.schedule(context, dao.getTask(id, user, workspace)!!, replace = true)
            val first = active()
            assertEquals(1, dao.reschedule(id, user, workspace, date + 86_400_000L))
            PlannerReminders.schedule(context, dao.getTask(id, user, workspace)!!, replace = true)
            var replacement: WorkInfo? = null
            repeat(100) {
                replacement = workManager.getWorkInfosForUniqueWork(name).get()
                    .firstOrNull { !it.state.isFinished && it.id != first.id }
                if (replacement != null) return@repeat
                delay(50)
            }
            assertNotNull(replacement)
            assertEquals(1, dao.markComplete(id, user, workspace))
            PlannerReminders.schedule(context, dao.getTask(id, user, workspace)!!, replace = true)
            var remaining = 1
            repeat(100) {
                remaining = workManager.getWorkInfosForUniqueWork(name).get().count { !it.state.isFinished }
                if (remaining != 0) delay(50)
            }
            assertEquals(0, remaining)
        } finally {
            workManager.cancelUniqueWork(name).result.get()
        }
    }
}
