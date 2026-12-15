package com.example.dailylearn.feature.account.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class AuthMode { SIGN_IN, REGISTER, RESET_PASSWORD }

internal data class AuthUiState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val displayName: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val fieldErrors: Map<AuthField, FieldError> = emptyMap(),
    val isSubmitting: Boolean = false,
    val error: AuthError? = null,
    val resetEmailSent: Boolean = false,
    val sessionExpired: Boolean = false,
)

internal class AuthViewModel(
    private val auth: AuthRepository,
    sessionExpired: Boolean = false,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AuthUiState(sessionExpired = sessionExpired))
    val state = mutableState.asStateFlow()

    fun onModeSelected(mode: AuthMode) = mutableState.update {
        it.copy(mode = mode, password = "", confirmPassword = "", fieldErrors = emptyMap(), error = null,
            resetEmailSent = false)
    }

    fun onDisplayNameChanged(value: String) = edit(AuthField.DISPLAY_NAME) { copy(displayName = value) }
    fun onEmailChanged(value: String) = edit(AuthField.EMAIL) { copy(email = value) }
    fun onPasswordChanged(value: String) = edit(AuthField.PASSWORD) { copy(password = value) }
    fun onConfirmPasswordChanged(value: String) = edit(AuthField.CONFIRM_PASSWORD) { copy(confirmPassword = value) }

    fun onSubmit() {
        val current = mutableState.value
        if (current.isSubmitting) return
        val errors = validate(current)
        if (errors.isNotEmpty()) {
            mutableState.update { it.copy(fieldErrors = errors, error = null) }
            return
        }
        mutableState.update { it.copy(isSubmitting = true, error = null, sessionExpired = false) }
        viewModelScope.launch {
            try {
                when (current.mode) {
                    AuthMode.SIGN_IN -> auth.signIn(current.email, current.password)
                    AuthMode.REGISTER -> auth.register(current.displayName, current.email, current.password)
                    AuthMode.RESET_PASSWORD -> auth.sendPasswordReset(current.email)
                }
                mutableState.update {
                    val isReset = current.mode == AuthMode.RESET_PASSWORD
                    // After signing in, the form is ready for the next sign-in, for example after signing out.
                    it.copy(
                        isSubmitting = false, password = "", confirmPassword = "", resetEmailSent = isReset,
                        mode = if (isReset) AuthMode.RESET_PASSWORD else AuthMode.SIGN_IN,
                        displayName = if (isReset) it.displayName else "",
                    )
                }
            } catch (canceled: CancellationException) {
                throw canceled
            } catch (failure: AuthException) {
                mutableState.update { it.copy(isSubmitting = false, error = failure.error) }
            } catch (_: Exception) {
                mutableState.update { it.copy(isSubmitting = false, error = AuthError.UNAVAILABLE) }
            }
        }
    }

    private fun edit(field: AuthField, change: AuthUiState.() -> AuthUiState) = mutableState.update {
        it.change().copy(fieldErrors = it.fieldErrors - field, error = null, resetEmailSent = false)
    }

    private fun validate(state: AuthUiState): Map<AuthField, FieldError> = buildMap {
        AuthValidation.email(state.email)?.let { put(AuthField.EMAIL, it) }
        when (state.mode) {
            AuthMode.SIGN_IN -> AuthValidation.signInPassword(state.password)?.let { put(AuthField.PASSWORD, it) }
            AuthMode.REGISTER -> {
                AuthValidation.displayName(state.displayName)?.let { put(AuthField.DISPLAY_NAME, it) }
                AuthValidation.newPassword(state.password)?.let { put(AuthField.PASSWORD, it) }
                AuthValidation.confirmation(state.password, state.confirmPassword)
                    ?.let { put(AuthField.CONFIRM_PASSWORD, it) }
            }
            AuthMode.RESET_PASSWORD -> Unit
        }
    }
}
