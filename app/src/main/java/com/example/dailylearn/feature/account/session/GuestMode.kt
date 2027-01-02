package com.example.dailylearn.feature.account.session

import android.content.Context
import androidx.core.content.edit
import com.example.dailylearn.core.model.ProfileKind
import com.example.dailylearn.core.model.StudySession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** F-TK03: remembers that this device is in guest mode. Guest data never leaves the device. */
internal class GuestMode(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("guest-mode", Context.MODE_PRIVATE)
    private val mutableActive = MutableStateFlow(preferences.getBoolean(KEY_ACTIVE, false))
    val active: StateFlow<Boolean> = mutableActive.asStateFlow()

    fun enter() = set(true)

    /** Returns to the sign-in screen. The guest profile keeps its data for the next visit. */
    fun leave() = set(false)

    private fun set(value: Boolean) {
        preferences.edit { putBoolean(KEY_ACTIVE, value) }
        mutableActive.value = value
    }

    companion object {
        // These IDs own the practice data saved by earlier Release builds. Changing them would orphan it.
        const val USER_ID = "guest-local"
        const val WORKSPACE_ID = "offline"
        private const val KEY_ACTIVE = "active"

        fun session(displayName: String, workspaceName: String) =
            StudySession(USER_ID, displayName, WORKSPACE_ID, workspaceName, ProfileKind.GUEST)
    }
}
