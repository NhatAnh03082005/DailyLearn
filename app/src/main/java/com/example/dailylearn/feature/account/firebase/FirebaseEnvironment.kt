package com.example.dailylearn.feature.account.firebase

import android.content.Context
import com.example.dailylearn.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage

/**
 * Single place that configures Firebase for F01–F05.
 *
 * A `google-services.json` or the `firebase*` Gradle properties select a real project. Without them the app
 * uses the `demo-dailylearn` project on the local Emulator Suite, as described in the README.
 */
internal object FirebaseEnvironment {
    private const val AUTH_PORT = 9099
    private const val FIRESTORE_PORT = 8080
    private const val STORAGE_PORT = 9199

    @Volatile
    private var initialized: FirebaseApp? = null

    val usesEmulator: Boolean
        get() = BuildConfig.FIREBASE_PROJECT_ID.startsWith("demo-") && BuildConfig.FIREBASE_EMULATOR_HOST.isNotBlank()

    /** False for a build without a real Firebase project; such a build only offers guest mode. */
    val isConfigured: Boolean
        get() = usesEmulator || !BuildConfig.FIREBASE_PROJECT_ID.startsWith("demo-")

    fun app(context: Context): FirebaseApp = initialized ?: synchronized(this) {
        initialized ?: create(context.applicationContext).also { initialized = it }
    }

    fun auth(context: Context): FirebaseAuth = FirebaseAuth.getInstance(app(context))

    fun firestore(context: Context): FirebaseFirestore = FirebaseFirestore.getInstance(app(context))

    fun storage(context: Context): FirebaseStorage = FirebaseStorage.getInstance(app(context))

    private fun create(context: Context): FirebaseApp {
        val existing = FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
        val app = existing ?: FirebaseApp.initializeApp(
            context,
            FirebaseOptions.Builder()
                .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                .setApiKey(BuildConfig.FIREBASE_API_KEY)
                .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                .setStorageBucket(BuildConfig.FIREBASE_STORAGE_BUCKET)
                .build(),
        )
        val storage = FirebaseStorage.getInstance(app)
        // Fail fast when offline so screens can show the offline state instead of waiting for minutes.
        storage.maxDownloadRetryTimeMillis = 15_000
        storage.maxOperationRetryTimeMillis = 15_000
        storage.maxUploadRetryTimeMillis = 60_000
        if (existing == null && usesEmulator) {
            val host = BuildConfig.FIREBASE_EMULATOR_HOST
            FirebaseAuth.getInstance(app).useEmulator(host, AUTH_PORT)
            FirebaseFirestore.getInstance(app).useEmulator(host, FIRESTORE_PORT)
            storage.useEmulator(host, STORAGE_PORT)
        }
        return app
    }
}
