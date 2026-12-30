package com.example.dailylearn.di

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.journey.data.FlameReminderStore
import com.example.dailylearn.feature.journey.data.FlameReminders
import com.example.dailylearn.feature.journey.data.LocalFlameReminderSettings
import com.example.dailylearn.feature.journey.domain.FlameReminderSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow

internal object FlameReminderModule {
    fun settings(context: Context, userId: String, activeUser: StateFlow<String?>): FlameReminderSettingsRepository {
        val appContext = context.applicationContext
        return LocalFlameReminderSettings(userId, FlameReminderStore(appContext), activeUser) {
            FlameReminders.reconcile(appContext, FlameReminderWorker::class.java)
        }
    }

    fun activate(context: Context, userId: String?) {
        // Ignore a stale session effect after Firebase has already switched accounts.
        if (BuildConfig.FIREBASE_AUTH && FirebaseEnvironment.auth(context).currentUser?.uid != userId) return
        FlameReminders.activate(context, userId, FlameReminderWorker::class.java)
    }

    /** Guest IDs come from the session host; a guest is active only while Firebase is signed out. */
    fun activateGuest(context: Context, userId: String) {
        require(userId.isNotBlank())
        if (BuildConfig.FIREBASE_AUTH && FirebaseEnvironment.auth(context).currentUser != null) return
        FlameReminders.activate(context, userId, FlameReminderWorker::class.java, guest = true)
    }

    fun isSessionCurrent(context: Context, userId: String): Boolean {
        if (!BuildConfig.FIREBASE_AUTH) return true
        val current = FirebaseEnvironment.auth(context).currentUser?.uid
        return if (FlameReminderStore(context).isActiveGuest(userId)) current == null else current == userId
    }
}

class FlameReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            FlameReminders.check(applicationContext, { FlameReminderModule.isSessionCurrent(applicationContext, it) })
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
