package com.example.dailylearn.feature.account

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.model.DocumentMetadata
import com.example.dailylearn.core.model.StudySession
import com.example.dailylearn.core.ui.FeatureScreen

@Composable
internal fun AccountScreen(
    session: StudySession,
    document: DocumentMetadata,
    onOpenDocument: () -> Unit,
    onBack: () -> Unit,
) {
    FeatureScreen(stringResource(R.string.feature_account), onBack) {
        Text(session.workspaceName, style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.demo_session, session.displayName))
        ElevatedCard {
            Column(Modifier.padding(16.dp)) {
                Text(document.fileName, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.document_details, document.documentVersion, document.pageCount)
                )
                TextButton(onClick = onOpenDocument) {
                    Text(stringResource(R.string.open_pdf))
                }
            }
        }
    }
}
