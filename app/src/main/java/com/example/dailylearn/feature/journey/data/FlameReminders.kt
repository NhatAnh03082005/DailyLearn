package com.example.dailylearn.feature.journey.data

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
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import com.example.dailylearn.MainActivity
import com.example.dailylearn.R
import com.example.dailylearn.feature.journey.domain.FlameReminderPolicy
import com.example.dailylearn.feature.journey.domain.FLAME_REMINDER_CHANNEL
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.Callable

internal object FlameReminders {
    private const val WORK = "daily-flame-reminder"
    private const val NOTIFICATION_ID = 40103
    const val OPEN_PRACTICE = "com.example.dailylearn.OPEN_PRACTICE"

    fun activate(context: Context, userId: String?, worker: Class<out ListenableWorker>, guest: Boolean = false) {
        val store = FlameReminderStore(context)
        val previous = store.activeUser()
        val previousGuest = previous?.let(store::isActiveGuest) == true
        store.activate(userId, guest)
        if (previous != userId || previousGuest != (userId != null && guest)) {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
        reconcile(context, worker)
    }

    fun reconcile(context: Context, worker: Class<out ListenableWorker>) {
        FlameReminderStore(context).withActiveSettings { _, settings ->
            schedule(context, settings?.enabled == true, worker)
        }
    }

    fun schedule(context: Context, enabled: Boolean, worker: Class<out ListenableWorker>) {
        val manager = WorkManager.getInstance(context)
        if (!enabled) {
            manager.cancelUniqueWork(WORK)
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } else {
            val request = PeriodicWorkRequest.Builder(worker, 15, TimeUnit.MINUTES).build()
            manager.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }

    suspend fun check(context: Context, sessionMatches: (String) -> Boolean, clock: () -> Calendar = { Calendar.getInstance() }) {
        val now = clock()
        val store = FlameReminderStore(context)
        val userId = store.activeUser() ?: return
        if (!sessionMatches(userId)) return
        val settings = store.settings(userId)
        val date = localDate(now)
        if (!settings.enabled || !canNotify(context)) return
        if (!FlameReminderPolicy.shouldNotify(settings.enabled, true, now.get(Calendar.HOUR_OF_DAY),
                now.get(Calendar.MINUTE), settings.hour, settings.minute, false, store.sentToday(userId, date))) return
        val database = StudyJourneyDatabase.get(context)
        database.runInTransaction(Callable {
            val current = clock()
            if (localDate(current) == date && sessionMatches(userId) &&
                FlameReminderPolicy.shouldNotify(settings.enabled, canNotify(context), current.get(Calendar.HOUR_OF_DAY),
                    current.get(Calendar.MINUTE), settings.hour, settings.minute, false, store.sentToday(userId, date)) &&
                !database.journey().hasStudyDay(userId, date)) {
                store.postIfCurrent(userId, settings, date) { sessionMatches(userId) && post(context) }
            }
            Unit
        })
    }

    private fun localDate(now: Calendar): String = String.format(Locale.ROOT, "%04d-%02d-%02d", now.get(Calendar.YEAR),
        now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED) return false
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(FLAME_REMINDER_CHANNEL, context.getString(R.string.flame_channel),
                NotificationManager.IMPORTANCE_DEFAULT))
            if (manager.getNotificationChannel(FLAME_REMINDER_CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        }
        return true
    }

    private fun post(context: Context): Boolean {
        if (!canNotify(context)) return false
        val intent = Intent(context, MainActivity::class.java).apply {
            action = OPEN_PRACTICE
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val open = PendingIntent.getActivity(context, NOTIFICATION_ID, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, FLAME_REMINDER_CHANNEL)
            .setSmallIcon(R.drawable.ic_flame_notification)
            .setContentTitle(context.getString(R.string.flame_notification_title))
            .setContentText(context.getString(R.string.flame_notification_body))
            .setContentIntent(open).setAutoCancel(true).build()
        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) { false }
    }
}
