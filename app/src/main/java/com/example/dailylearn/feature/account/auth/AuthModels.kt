package com.example.dailylearn.feature.account.auth

import kotlinx.coroutines.flow.StateFlow

internal data class AuthUser(
    val userId: String,
    val email: String,
    val displayName: String,
    val isEmailVerified: Boolean,
)

internal enum class AuthError {
    INVALID_EMAIL,
    INVALID_CREDENTIALS,
    EMAIL_IN_USE,
    WEAK_PASSWORD,
    USER_DISABLED,
    TOO_MANY_REQUESTS,
    SESSION_EXPIRED,
    OFFLINE,
    UNAVAILABLE,
}

internal class AuthException(val error: AuthError, cause: Throwable? = null) : Exception(error.name, cause)

/** F01 boundary. Firebase is one implementation; UI tests use an in-memory one. */
internal interface AuthRepository {
    val currentUser: StateFlow<AuthUser?>

    suspend fun signIn(email: String, password: String): AuthUser

    suspend fun register(displayName: String, email: String, password: String): AuthUser

    suspend fun sendEmailVerification()

    suspend fun sendPasswordReset(email: String)

    /**
     * Reloads the account and refreshes its ID token. Throws [AuthException] with [AuthError.SESSION_EXPIRED]
     * after signing out locally when the account was deleted, disabled or its token was revoked.
     */
    suspend fun refreshSession(): AuthUser?

    suspend fun updateDisplayName(displayName: String)

    suspend fun idToken(forceRefresh: Boolean = false): String?

    fun signOut()
}

internal enum class AuthField { DISPLAY_NAME, EMAIL, PASSWORD, CONFIRM_PASSWORD }

internal enum class FieldError { REQUIRED, INVALID_EMAIL, PASSWORD_TOO_SHORT, PASSWORD_NEEDS_LETTER_AND_DIGIT, MISMATCH, TOO_LONG }

internal object AuthValidation {
    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_DISPLAY_NAME_LENGTH = 60
    private val emailPattern = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")

    fun email(value: String): FieldError? = when {
        value.isBlank() -> FieldError.REQUIRED
        !emailPattern.matches(value.trim()) -> FieldError.INVALID_EMAIL
        else -> null
    }

    /** Sign-in only checks presence so that older accounts with shorter passwords still work. */
    fun signInPassword(value: String): FieldError? = if (value.isEmpty()) FieldError.REQUIRED else null

    fun newPassword(value: String): FieldError? = when {
        value.isEmpty() -> FieldError.REQUIRED
        value.length < MIN_PASSWORD_LENGTH -> FieldError.PASSWORD_TOO_SHORT
        value.none(Char::isLetter) || value.none(Char::isDigit) -> FieldError.PASSWORD_NEEDS_LETTER_AND_DIGIT
        else -> null
    }

    fun confirmation(password: String, confirmation: String): FieldError? = when {
        confirmation.isEmpty() -> FieldError.REQUIRED
        password != confirmation -> FieldError.MISMATCH
        else -> null
    }

    fun displayName(value: String): FieldError? = when {
        value.isBlank() -> FieldError.REQUIRED
        value.trim().length > MAX_DISPLAY_NAME_LENGTH -> FieldError.TOO_LONG
        else -> null
    }

    /** Maps Firebase Auth error codes (for example `ERROR_EMAIL_ALREADY_IN_USE`) to messages the UI can show. */
    fun errorForFirebaseCode(code: String?): AuthError = when (code) {
        "ERROR_INVALID_EMAIL" -> AuthError.INVALID_EMAIL
        "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND", "ERROR_INVALID_CREDENTIAL" -> AuthError.INVALID_CREDENTIALS
        "ERROR_EMAIL_ALREADY_IN_USE", "ERROR_CREDENTIAL_ALREADY_IN_USE" -> AuthError.EMAIL_IN_USE
        "ERROR_WEAK_PASSWORD" -> AuthError.WEAK_PASSWORD
        "ERROR_USER_DISABLED" -> AuthError.USER_DISABLED
        "ERROR_TOO_MANY_REQUESTS" -> AuthError.TOO_MANY_REQUESTS
        "ERROR_USER_TOKEN_EXPIRED", "ERROR_INVALID_USER_TOKEN", "ERROR_REQUIRES_RECENT_LOGIN" ->
            AuthError.SESSION_EXPIRED
        "ERROR_NETWORK_REQUEST_FAILED" -> AuthError.OFFLINE
        else -> AuthError.UNAVAILABLE
    }
}
