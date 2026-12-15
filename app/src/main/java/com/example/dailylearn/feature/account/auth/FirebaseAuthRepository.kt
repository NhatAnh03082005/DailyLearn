package com.example.dailylearn.feature.account.auth

import com.example.dailylearn.feature.account.firebase.await
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class FirebaseAuthRepository(private val auth: FirebaseAuth) : AuthRepository {
    private val user = MutableStateFlow(auth.currentUser?.toAuthUser())
    override val currentUser: StateFlow<AuthUser?> = user.asStateFlow()

    // Firebase reports a new account before its display name is saved; the session must not start until then.
    @Volatile
    private var registering = false

    init {
        auth.addAuthStateListener { firebase ->
            val current = firebase.currentUser
            if (current == null || !registering) user.value = current?.toAuthUser()
        }
    }

    override suspend fun signIn(email: String, password: String): AuthUser = authCall {
        val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
        publish(requireNotNull(result.user))
    }

    override suspend fun register(displayName: String, email: String, password: String): AuthUser = authCall {
        registering = true
        try {
            val created = requireNotNull(auth.createUserWithEmailAndPassword(email.trim(), password).await().user)
            created.updateProfile(userProfileChangeRequest { this.displayName = displayName.trim() }).await()
            // A failed verification email must not undo the registration; the user can resend it later.
            runCatching { created.sendEmailVerification().await() }
            publish(created)
        } finally {
            registering = false
            // If saving the name failed, the account still exists and is signed in.
            if (user.value?.userId != auth.currentUser?.uid) user.value = auth.currentUser?.toAuthUser()
        }
    }

    override suspend fun sendEmailVerification() = authCall {
        val current = auth.currentUser ?: throw AuthException(AuthError.SESSION_EXPIRED)
        current.sendEmailVerification().await()
        Unit
    }

    override suspend fun sendPasswordReset(email: String) = authCall {
        auth.sendPasswordResetEmail(email.trim()).await()
        Unit
    }

    override suspend fun refreshSession(): AuthUser? {
        val current = auth.currentUser ?: return null
        return try {
            current.reload().await()
            current.getIdToken(true).await()
            publish(auth.currentUser ?: return null)
        } catch (canceled: CancellationException) {
            throw canceled
        } catch (failure: FirebaseAuthInvalidUserException) {
            auth.signOut()
            throw AuthException(AuthError.SESSION_EXPIRED, failure)
        } catch (failure: FirebaseAuthException) {
            val error = AuthValidation.errorForFirebaseCode(failure.errorCode)
            if (error == AuthError.SESSION_EXPIRED || error == AuthError.USER_DISABLED) {
                auth.signOut()
                throw AuthException(AuthError.SESSION_EXPIRED, failure)
            }
            throw AuthException(error, failure)
        } catch (failure: Exception) {
            throw failure.toAuthException()
        }
    }

    override suspend fun updateDisplayName(displayName: String) = authCall {
        val current = auth.currentUser ?: throw AuthException(AuthError.SESSION_EXPIRED)
        current.updateProfile(userProfileChangeRequest { this.displayName = displayName.trim() }).await()
        publish(current)
        Unit
    }

    override suspend fun idToken(forceRefresh: Boolean): String? = authCall {
        auth.currentUser?.getIdToken(forceRefresh)?.await()?.token
    }

    override fun signOut() {
        auth.signOut()
        user.value = null
    }

    private fun publish(firebaseUser: FirebaseUser): AuthUser = firebaseUser.toAuthUser().also { user.value = it }

    private suspend fun <T> authCall(block: suspend () -> T): T = try {
        block()
    } catch (canceled: CancellationException) {
        throw canceled
    } catch (failure: AuthException) {
        throw failure
    } catch (failure: Exception) {
        throw failure.toAuthException()
    }

    private fun Exception.toAuthException(): AuthException = when (this) {
        is FirebaseAuthException -> AuthException(AuthValidation.errorForFirebaseCode(errorCode), this)
        is FirebaseNetworkException -> AuthException(AuthError.OFFLINE, this)
        is FirebaseTooManyRequestsException -> AuthException(AuthError.TOO_MANY_REQUESTS, this)
        else -> AuthException(AuthError.UNAVAILABLE, this)
    }
}

private fun FirebaseUser.toAuthUser() = AuthUser(
    userId = uid,
    email = email.orEmpty(),
    displayName = displayName.orEmpty(),
    isEmailVerified = isEmailVerified,
)
