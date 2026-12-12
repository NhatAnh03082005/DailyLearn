package com.example.dailylearn.feature.knowledge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen

@Composable
internal fun SummaryPreviewScreen(fileName: String, onBack: () -> Unit) {
    FeatureScreen(stringResource(R.string.summary_preview_title), onBack) {
        KnowledgePreviewStatus()
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.summary_preview_settings),
                    style = MaterialTheme.typography.titleMedium,
                )
                SummarySetting(stringResource(R.string.summary_preview_document), fileName)
                SummarySetting(
                    stringResource(R.string.summary_preview_length),
                    stringResource(R.string.summary_preview_length_short),
                )
                Button(onClick = {}, enabled = false) {
                    Text(stringResource(R.string.summary_preview_generate))
                }
            }
        }
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.summary_preview_example),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(R.string.summary_preview_definition))
                Text(stringResource(R.string.summary_preview_rule))
                Text(
                    stringResource(R.string.summary_preview_source, fileName),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SummarySetting(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
