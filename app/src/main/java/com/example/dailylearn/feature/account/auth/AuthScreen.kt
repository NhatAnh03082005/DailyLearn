package com.example.dailylearn.feature.account.auth

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyGlyph
import com.example.dailylearn.core.ui.StudyIcon
import com.example.dailylearn.core.ui.StudyPanel

@Composable
internal fun AuthScreen(model: AuthViewModel, onGuest: (() -> Unit)? = null) {
    val state by model.state.collectAsStateWithLifecycle()
    val title = when (state.mode) {
        AuthMode.SIGN_IN -> R.string.account_sign_in_title
        AuthMode.REGISTER -> R.string.account_register_title
        AuthMode.RESET_PASSWORD -> R.string.account_reset_title
    }
    FeatureScreen(stringResource(title)) {
        val description = when (state.mode) {
            AuthMode.SIGN_IN -> R.string.auth_brand_description
            AuthMode.REGISTER -> R.string.auth_register_description
            AuthMode.RESET_PASSWORD -> R.string.auth_reset_description
        }
        StudyPanel(color = MaterialTheme.colorScheme.primaryContainer) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val ink = MaterialTheme.colorScheme.onPrimaryContainer
                StudyIcon(StudyGlyph.BOOK, tint = ink)
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium, color = ink)
            }
            Text(
                stringResource(description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        if (state.sessionExpired) {
            Text(stringResource(R.string.account_session_expired), color = MaterialTheme.colorScheme.error)
        }
        if (state.mode == AuthMode.REGISTER) {
            AuthTextField(
                value = state.displayName,
                onValueChange = model::onDisplayNameChanged,
                label = R.string.account_display_name,
                error = state.fieldErrors[AuthField.DISPLAY_NAME],
                enabled = !state.isSubmitting,
            )
        }
        AuthTextField(
            value = state.email,
            onValueChange = model::onEmailChanged,
            label = R.string.account_email,
            error = state.fieldErrors[AuthField.EMAIL],
            enabled = !state.isSubmitting,
            keyboardType = KeyboardType.Email,
        )
        if (state.mode != AuthMode.RESET_PASSWORD) {
            AuthTextField(
                value = state.password,
                onValueChange = model::onPasswordChanged,
                label = R.string.account_password,
                error = state.fieldErrors[AuthField.PASSWORD],
                enabled = !state.isSubmitting,
                keyboardType = KeyboardType.Password,
                isPassword = true,
            )
        }
        if (state.mode == AuthMode.REGISTER) {
            AuthTextField(
                value = state.confirmPassword,
                onValueChange = model::onConfirmPasswordChanged,
                label = R.string.account_confirm_password,
                error = state.fieldErrors[AuthField.CONFIRM_PASSWORD],
                enabled = !state.isSubmitting,
                keyboardType = KeyboardType.Password,
                isPassword = true,
            )
            Text(stringResource(R.string.account_password_rule, AuthValidation.MIN_PASSWORD_LENGTH))
        }
        state.error?.let { Text(stringResource(it.message()), color = MaterialTheme.colorScheme.error) }
        if (state.resetEmailSent) Text(stringResource(R.string.account_reset_sent))
        Button(
            onClick = model::onSubmit,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(
                    when (state.mode) {
                        AuthMode.SIGN_IN -> R.string.account_sign_in
                        AuthMode.REGISTER -> R.string.account_register
                        AuthMode.RESET_PASSWORD -> R.string.account_send_reset
                    }
                )
            )
        }
        if (state.isSubmitting) CircularProgressIndicator()
        when (state.mode) {
            AuthMode.SIGN_IN -> {
                TextButton(onClick = { model.onModeSelected(AuthMode.REGISTER) }, enabled = !state.isSubmitting) {
                    Text(stringResource(R.string.account_go_register))
                }
                TextButton(
                    onClick = { model.onModeSelected(AuthMode.RESET_PASSWORD) },
                    enabled = !state.isSubmitting,
                ) { Text(stringResource(R.string.account_go_reset)) }
                if (onGuest != null) {
                    OutlinedButton(onClick = onGuest, enabled = !state.isSubmitting, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.guest_start))
                    }
                    Text(
                        stringResource(R.string.guest_start_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            AuthMode.REGISTER, AuthMode.RESET_PASSWORD -> TextButton(
                onClick = { model.onModeSelected(AuthMode.SIGN_IN) },
                enabled = !state.isSubmitting,
            ) { Text(stringResource(R.string.account_go_sign_in)) }
        }
    }
}

@Composable
private fun AuthTextField(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes label: Int,
    error: FieldError?,
    enabled: Boolean,
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        isError = error != null,
        supportingText = error?.let { { Text(stringResource(it.message())) } },
        enabled = enabled,
        singleLine = true,
        visualTransformation = if (isPassword) PasswordVisualTransformation() else
            androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
}

@StringRes
internal fun AuthError.message(): Int = when (this) {
    AuthError.INVALID_EMAIL -> R.string.account_error_invalid_email
    AuthError.INVALID_CREDENTIALS -> R.string.account_error_credentials
    AuthError.EMAIL_IN_USE -> R.string.account_error_email_in_use
    AuthError.WEAK_PASSWORD -> R.string.account_error_weak_password
    AuthError.USER_DISABLED -> R.string.account_error_disabled
    AuthError.TOO_MANY_REQUESTS -> R.string.account_error_too_many
    AuthError.SESSION_EXPIRED -> R.string.account_session_expired
    AuthError.OFFLINE -> R.string.error_offline
    AuthError.UNAVAILABLE -> R.string.account_error_unavailable
}

@StringRes
internal fun FieldError.message(): Int = when (this) {
    FieldError.REQUIRED -> R.string.account_field_required
    FieldError.INVALID_EMAIL -> R.string.account_error_invalid_email
    FieldError.PASSWORD_TOO_SHORT -> R.string.account_field_password_short
    FieldError.PASSWORD_NEEDS_LETTER_AND_DIGIT -> R.string.account_field_password_mix
    FieldError.MISMATCH -> R.string.account_field_mismatch
    FieldError.TOO_LONG -> R.string.account_field_too_long
}
