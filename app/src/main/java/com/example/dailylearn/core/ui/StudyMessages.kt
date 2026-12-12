package com.example.dailylearn.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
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
internal fun StudyError(code: ErrorCode) {
    val message = when (code) {
        ErrorCode.INVALID_INPUT -> R.string.error_invalid_input
        ErrorCode.UNAUTHENTICATED -> R.string.error_unauthenticated
        ErrorCode.FORBIDDEN -> R.string.error_forbidden
        ErrorCode.NOT_FOUND -> R.string.error_fixture_not_found
        ErrorCode.OFFLINE -> R.string.error_offline
        ErrorCode.QUOTA_EXCEEDED -> R.string.error_quota
        ErrorCode.UNAVAILABLE -> R.string.error_unavailable
        ErrorCode.CONFLICT -> R.string.error_version_conflict
    }
    Text(stringResource(message), color = MaterialTheme.colorScheme.error)
}
