package com.example.dailylearn.feature.account

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.feature.account.auth.AuthError
import com.example.dailylearn.feature.account.auth.AuthException
import com.example.dailylearn.feature.account.auth.AuthRepository
import com.example.dailylearn.feature.account.auth.AuthUser
import com.example.dailylearn.feature.account.data.AccountDatabase
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal val testContext get() = InstrumentationRegistry.getInstrumentation().targetContext

internal fun inMemoryAccountDatabase(): AccountDatabase =
    Room.inMemoryDatabaseBuilder(testContext, AccountDatabase::class.java).allowMainThreadQueries().build()

internal val sessionA = StudySession("user-a", "An", "demo-math", "Ôn Toán")
internal val sessionB = StudySession("user-b", "Bình", "demo-math", "Ôn Toán")

/** Copies the bundled seminar PDF (debug assets) to a private file. */
internal fun samplePdf(name: String = "derivatives-test.pdf"): File {
    val file = File(testContext.cacheDir, name)
    testContext.assets.open("seminar/derivatives.pdf").use { input -> file.outputStream().use { input.copyTo(it) } }
    return file
}

internal fun sampleImage(name: String = "ocr-test.png"): File {
    val file = File(testContext.cacheDir, name)
    testContext.assets.open("seminar/ocr-power-rule.png").use { input -> file.outputStream().use { input.copyTo(it) } }
    return file
}

/** In-memory accounts with the same rules the UI expects from Firebase Auth. */
internal class FakeAuthRepository : AuthRepository {
    private val accounts = mutableMapOf<String, Pair<String, AuthUser>>()
    private val user = MutableStateFlow<AuthUser?>(null)
    override val currentUser: StateFlow<AuthUser?> = user
    val resetRequests = mutableListOf<String>()
    var offline = false

    override suspend fun signIn(email: String, password: String): AuthUser {
        if (offline) throw AuthException(AuthError.OFFLINE)
        val account = accounts[email.trim()]
        if (account == null || account.first != password) throw AuthException(AuthError.INVALID_CREDENTIALS)
        user.value = account.second
        return account.second
    }

    override suspend fun register(displayName: String, email: String, password: String): AuthUser {
        if (accounts.containsKey(email.trim())) throw AuthException(AuthError.EMAIL_IN_USE)
        val created = AuthUser("uid-${accounts.size + 1}", email.trim(), displayName.trim(), isEmailVerified = false)
        accounts[email.trim()] = password to created
        user.value = created
        return created
    }

    override suspend fun sendEmailVerification() = Unit

    override suspend fun sendPasswordReset(email: String) {
        resetRequests += email.trim()
    }

    override suspend fun refreshSession(): AuthUser? = user.value

    override suspend fun updateDisplayName(displayName: String) {
        user.value = user.value?.copy(displayName = displayName)
    }

    override suspend fun idToken(forceRefresh: Boolean): String? = user.value?.let { "token-${it.userId}" }

    override fun signOut() {
        user.value = null
    }
}
