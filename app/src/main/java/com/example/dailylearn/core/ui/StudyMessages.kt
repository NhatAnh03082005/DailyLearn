package com.example.dailylearn.core.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.model.Citation

@Composable
internal fun CitationLink(citation: Citation, onOpen: (Citation) -> Unit) {
    TextButton(onClick = { onOpen(citation) }) {
        Text(stringResource(R.string.open_source_page, citation.pageNumber))
    }
}

@Composable
internal fun StudyError(code: ErrorCode, @StringRes messageOverride: Int? = null) {
    val message = messageOverride ?: when (code) {
        ErrorCode.INVALID_INPUT -> R.string.error_invalid_input
        ErrorCode.UNAUTHENTICATED -> R.string.error_unauthenticated
        ErrorCode.FORBIDDEN -> R.string.error_forbidden
        ErrorCode.NOT_FOUND -> R.string.error_fixture_not_found
        ErrorCode.OFFLINE -> R.string.error_offline
        ErrorCode.QUOTA_EXCEEDED -> R.string.error_quota
        ErrorCode.UNAVAILABLE -> R.string.error_unavailable
        ErrorCode.CONFLICT -> R.string.error_version_conflict
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Text(stringResource(message), modifier = Modifier.padding(12.dp))
    }
}
