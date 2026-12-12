package com.example.dailylearn.feature.account

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.model.IndexStatus
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError

@Composable
internal fun AccountScreen(
    session: StudySession,
    documents: List<DocumentMetadata>,
    onOpenDocument: (DocumentMetadata) -> Unit,
    onBack: () -> Unit,
    onUpload: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    uploading: Boolean = false,
    error: ErrorCode? = null,
    onSetIndexed: ((DocumentMetadata, Boolean) -> Unit)? = null,
    onReplace: ((DocumentMetadata) -> Unit)? = null,
) {
    FeatureScreen(stringResource(R.string.feature_account), onBack) {
        Text(session.workspaceName, style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.demo_session, session.displayName))
        if (onUpload != null) {
            Button(onClick = onUpload, enabled = !refreshing && !uploading) {
                Text(stringResource(R.string.upload_pdf))
            }
        }
        if (uploading) Text(stringResource(R.string.upload_pdf_indexing))
        if (refreshing || uploading) CircularProgressIndicator()
        if (error != null) {
            if (error == ErrorCode.INVALID_INPUT) {
                Text(stringResource(R.string.upload_pdf_invalid), color = MaterialTheme.colorScheme.error)
            } else {
                StudyError(error)
                if (onRefresh != null) {
                    TextButton(onClick = onRefresh) { Text(stringResource(R.string.upload_pdf_refresh)) }
                }
            }
        }
        documents.forEach { document ->
            ElevatedCard {
                Column(Modifier.padding(16.dp)) {
                    Text(document.fileName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.document_details, document.documentVersion, document.pageCount)
                    )
                    TextButton(onClick = { onOpenDocument(document) }) {
                        Text(stringResource(R.string.open_pdf))
                    }
                    if (onSetIndexed != null && document.documentId.startsWith("upload-")) {
                        if (onReplace != null) {
                            TextButton(enabled = !refreshing && !uploading, onClick = { onReplace(document) }) {
                                Text(stringResource(R.string.document_replace))
                            }
                        }
                        Text(
                            stringResource(
                                when (document.indexStatus) {
                                    IndexStatus.READY -> R.string.index_ready
                                    IndexStatus.PENDING -> R.string.index_removed
                                    IndexStatus.INDEXING -> R.string.index_processing
                                    IndexStatus.FAILED -> R.string.index_failed
                                    IndexStatus.STALE -> R.string.index_stale
                                }
                            )
                        )
                        if (document.indexStatus == IndexStatus.READY || document.indexStatus == IndexStatus.STALE) {
                            TextButton(
                                enabled = !refreshing && !uploading,
                                onClick = { onSetIndexed(document, false) },
                            ) { Text(stringResource(R.string.index_remove)) }
                        }
                        TextButton(
                            enabled = !refreshing && !uploading && document.indexStatus != IndexStatus.INDEXING,
                            onClick = { onSetIndexed(document, true) },
                        ) { Text(stringResource(R.string.index_rebuild)) }
                    }
                }
            }
        }
    }
}
