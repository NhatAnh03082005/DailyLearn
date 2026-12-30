package com.example.dailylearn.feature.journey.data

import android.content.Context
import android.annotation.SuppressLint
import android.content.SharedPreferences
import com.example.dailylearn.feature.journey.domain.FlameReminderSettings
import com.example.dailylearn.feature.journey.domain.FlameReminderSettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

/** Private local preferences; all mutations and notification claims use the same process lock. */
// SharedPreferences.edit(commit = true) discards the Boolean needed to report persistence failures.
@SuppressLint("UseKtx")
internal class FlameReminderStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("flame_reminder", Context.MODE_PRIVATE)

    fun settings(userId: String): FlameReminderSettings = synchronized(lock) {
        FlameReminderSettings(prefs.getBoolean(key(userId, "enabled"), false),
            prefs.getInt(key(userId, "hour"), 20), prefs.getInt(key(userId, "minute"), 0))
    }

    fun observe(userId: String): Flow<FlameReminderSettings> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(settings(userId)) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(settings(userId))
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun activeUser(): String? = synchronized(lock) { prefs.getString("active_user", null) }

    fun isActiveGuest(userId: String): Boolean = synchronized(lock) {
        prefs.getString("active_user", null) == userId && prefs.getBoolean("active_guest", false)
    }

    fun withActiveSettings(action: (String?, FlameReminderSettings?) -> Unit) = synchronized(lock) {
        val active = prefs.getString("active_user", null)
        action(active, active?.let(::settings))
    }

    fun activate(userId: String?, guest: Boolean = false) = synchronized(lock) {
        check(prefs.edit().putString("active_user", userId).putBoolean("active_guest", userId != null && guest).commit())
    }

    fun update(userId: String, settings: FlameReminderSettings) = synchronized(lock) {
        require(settings.hour in 0..23 && settings.minute in 0..59)
        check(prefs.getString("active_user", null) == userId)
        check(prefs.edit().putBoolean(key(userId, "enabled"), settings.enabled)
            .putInt(key(userId, "hour"), settings.hour).putInt(key(userId, "minute"), settings.minute).commit())
    }

    fun sentToday(userId: String, date: String): Boolean = synchronized(lock) {
        date in sentDates(userId)
    }

    /** Rechecks session and preferences immediately before posting, serialized with sign-out and edits. */
    fun postIfCurrent(userId: String, expected: FlameReminderSettings, date: String, post: () -> Boolean): Boolean =
        synchronized(lock) {
            if (prefs.getString("active_user", null) != userId || settings(userId) != expected ||
                !expected.enabled || sentToday(userId, date)) return@synchronized false
            // Remember dates independently: moving the clock or timezone back must not send a duplicate.
            val previous = sentDates(userId)
            check(prefs.edit().putStringSet(key(userId, "sent_dates"), previous + date)
                .remove(key(userId, "sent")).commit())
            if (post()) return@synchronized true
            check(prefs.edit().putStringSet(key(userId, "sent_dates"), previous).commit())
            false
        }

    private fun sentDates(userId: String): Set<String> =
        prefs.getStringSet(key(userId, "sent_dates"), emptySet()).orEmpty().toSet() +
            listOfNotNull(prefs.getString(key(userId, "sent"), null))

    private fun key(userId: String, suffix: String) = "$userId:$suffix"
    private companion object { val lock = Any() }
}

internal class LocalFlameReminderSettings(
    private val userId: String,
    private val store: FlameReminderStore,
    private val activeUser: StateFlow<String?>,
    private val onChange: (FlameReminderSettings) -> Unit,
) : FlameReminderSettingsRepository {
    override fun observe(): Flow<FlameReminderSettings> = combine(store.observe(userId), activeUser) { settings, current ->
        check(current == userId)
        settings
    }
    override suspend fun setEnabled(enabled: Boolean) = update { it.copy(enabled = enabled) }
    override suspend fun setTime(hour: Int, minute: Int) = update { it.copy(hour = hour, minute = minute) }

    private suspend fun update(transform: (FlameReminderSettings) -> FlameReminderSettings) = withContext(Dispatchers.IO) {
        val next = transform(store.settings(userId))
        store.update(userId, next)
        onChange(next)
    }
}
