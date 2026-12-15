package com.example.dailylearn.feature.account.data

/** Shared validation for user-entered names such as workspaces and folders. */
internal enum class NameError {
    REQUIRED, TOO_LONG, DUPLICATE;

    companion object {
        fun check(name: String, maxLength: Int, existingNames: List<String>): NameError? {
            val trimmed = name.trim()
            return when {
                trimmed.isEmpty() -> REQUIRED
                trimmed.length > maxLength -> TOO_LONG
                existingNames.any { it.trim().equals(trimmed, ignoreCase = true) } -> DUPLICATE
                else -> null
            }
        }
    }
}
