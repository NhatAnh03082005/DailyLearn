package com.example.dailylearn.feature.planner

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.dailylearn.MainActivity
import com.example.dailylearn.R
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

internal object PlannerReminders {
    private const val RECONCILE = "planner-reminder-reconcile"
    private const val CHANNEL = "study-reminders"
    private const val TASK_ID = "taskId"
    private const val USER_ID = "userId"
    private const val WORKSPACE_ID = "workspaceId"
    private const val DATE = "date"

    fun initialize(context: Context) {
        val work = PeriodicWorkRequestBuilder<PlannerReminderReconcileWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(RECONCILE, ExistingPeriodicWorkPolicy.KEEP, work)
    }

    fun schedule(context: Context, task: StudyTask, replace: Boolean, dismissNotification: Boolean = false) {
        val manager = WorkManager.getInstance(context)
        val name = "planner-reminder-${task.id}"
        if (dismissNotification) NotificationManagerCompat.from(context).cancel(name, 0)
        if (!task.reminderEnabled || task.completed) {
            manager.cancelUniqueWork(name)
            NotificationManagerCompat.from(context).cancel(name, 0)
            return
        }
        if (task.remindedDateUtcMillis == task.scheduledDateUtcMillis) return
        val now = System.currentTimeMillis()
        val today = PlannerCalendar.today()
        if (task.scheduledDateUtcMillis < today) {
            manager.cancelUniqueWork(name)
            return
        }
        val utcDate = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = task.scheduledDateUtcMillis
        }
        val localTime = Calendar.getInstance().apply {
            clear()
            set(utcDate.get(Calendar.YEAR), utcDate.get(Calendar.MONTH), utcDate.get(Calendar.DAY_OF_MONTH), 9, 0, 0)
        }.timeInMillis
        val work = OneTimeWorkRequestBuilder<PlannerReminderWorker>()
            .setInitialDelay((localTime - now).coerceAtLeast(0), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(
                TASK_ID to task.id, USER_ID to task.userId,
                WORKSPACE_ID to task.workspaceId, DATE to task.scheduledDateUtcMillis,
            ))
            .build()
        manager.enqueueUniqueWork(name, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, work)
    }

    suspend fun reconcile(context: Context) {
        for (task in StudyPlannerDatabase.get(context).tasks().pendingReminders()) {
            schedule(context, task, replace = true)
        }
    }

    suspend fun notify(context: Context, params: WorkerParameters) {
        val data = params.inputData
        val id = data.getLong(TASK_ID, -1)
        val user = data.getString(USER_ID) ?: return
        val workspace = data.getString(WORKSPACE_ID) ?: return
        val date = data.getLong(DATE, -1)
        val dao = StudyPlannerDatabase.get(context).tasks()
        val task = dao.getTask(id, user, workspace) ?: return
        if (task.completed || !task.reminderEnabled || task.scheduledDateUtcMillis != date ||
            task.remindedDateUtcMillis == date || PlannerCalendar.today() != date
        ) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT)
            )
            if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.reminder_notification_title))
            .setContentText(context.getString(R.string.reminder_notification_body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            notifications.notify("planner-reminder-$id", 0, notification)
            dao.markReminded(id, user, workspace, date)
        } catch (_: SecurityException) {
            // Permission may have been revoked after the check.
        }
    }
}

class PlannerReminderWorker(context: Context, private val parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            PlannerReminders.notify(applicationContext, parameters)
            Result.success()
        } catch (canceled: CancellationException) {
            throw canceled
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

class PlannerReminderReconcileWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            PlannerReminders.reconcile(applicationContext)
            Result.success()
        } catch (canceled: CancellationException) {
            throw canceled
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
