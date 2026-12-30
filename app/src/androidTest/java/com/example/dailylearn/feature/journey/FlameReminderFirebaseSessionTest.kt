package com.example.dailylearn.feature.journey

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.rule.GrantPermissionRule
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.example.dailylearn.BuildConfig
import com.example.dailylearn.di.FlameReminderModule
import com.example.dailylearn.di.FlameReminderWorker
import com.example.dailylearn.feature.account.firebase.FirebaseEnvironment
import com.example.dailylearn.feature.account.firebase.await
import com.example.dailylearn.feature.journey.data.FlameReminderStore
import com.example.dailylearn.feature.journey.domain.FlameReminderSettings
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class FlameReminderFirebaseSessionTest {
    @get:Rule val permission = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    @Test fun staleAccountCannotReactivateOrSendAfterFirebaseSwitch() = runBlocking<Unit> {
        assumeTrue(BuildConfig.FIREBASE_AUTH && FirebaseEnvironment.usesEmulator)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val auth = FirebaseEnvironment.auth(context)
        val store = FlameReminderStore(context)
        val notifications = context.getSystemService(NotificationManager::class.java)
        val id = UUID.randomUUID().toString()
        try {
            auth.signOut()
            val first = withTimeout(30_000) { requireNotNull(auth.createUserWithEmailAndPassword("$id-a@example.invalid", id).await().user) }
            FlameReminderModule.activate(context, first.uid)
            store.update(first.uid, FlameReminderSettings(true, 0, 0))
            assertTrue(FlameReminderModule.isSessionCurrent(context, first.uid))
            auth.signOut()
            val second = withTimeout(30_000) { requireNotNull(auth.createUserWithEmailAndPassword("$id-b@example.invalid", id).await().user) }
            FlameReminderModule.activate(context, first.uid)
            assertFalse(FlameReminderModule.isSessionCurrent(context, first.uid))
            notifications.cancel(40103)
            assertEquals(ListenableWorker.Result.success(), TestListenableWorkerBuilder<FlameReminderWorker>(context).build().doWork())
            assertNull(notifications.activeNotifications.firstOrNull { it.id == 40103 })
            FlameReminderModule.activate(context, second.uid)
            assertEquals(second.uid, store.activeUser())
            assertTrue(FlameReminderModule.isSessionCurrent(context, second.uid))
            auth.signOut()
            FlameReminderModule.activate(context, null)
            assertNull(store.activeUser())
        } finally {
            auth.signOut()
            FlameReminderModule.activate(context, null)
            notifications.cancel(40103)
        }
    }
}
