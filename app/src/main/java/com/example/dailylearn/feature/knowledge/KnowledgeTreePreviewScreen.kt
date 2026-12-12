package com.example.dailylearn.feature.knowledge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen

@Composable
internal fun KnowledgeTreePreviewScreen(fileName: String, onBack: () -> Unit) {
    FeatureScreen(stringResource(R.string.tree_preview_title), onBack) {
        KnowledgePreviewStatus()
        Column(Modifier.fillMaxWidth()) {
            TopicNode(stringResource(R.string.tree_preview_root), fileName, root = true)
            TopicBranch(last = false) {
                TopicNode(
                    stringResource(R.string.tree_preview_definition),
                    stringResource(R.string.tree_preview_page, 1),
                )
                TopicBranch(last = true) {
                    TopicNode(
                        stringResource(R.string.tree_preview_tangent),
                        stringResource(R.string.tree_preview_page, 1),
                    )
                }
            }
            TopicBranch(last = true) {
                TopicNode(
                    stringResource(R.string.tree_preview_power_rule),
                    stringResource(R.string.tree_preview_page, 2),
                )
                TopicBranch(last = true) {
                    TopicNode(
                        stringResource(R.string.tree_preview_example),
                        stringResource(R.string.tree_preview_page, 2),
                    )
                }
            }
        }
    }
}

@Composable
private fun TopicBranch(last: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val connectorColor = MaterialTheme.colorScheme.outline
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val inset = 24.dp.toPx()
                val isRtl = layoutDirection == LayoutDirection.Rtl
                val spineX = if (isRtl) size.width - inset / 2 else inset / 2
                val nodeX = if (isRtl) size.width - inset else inset
                val junctionY = 30.dp.toPx()
                drawLine(
                    connectorColor,
                    Offset(spineX, 0f),
                    Offset(spineX, if (last) junctionY else size.height),
                    strokeWidth = 1.dp.toPx(),
                )
                drawLine(
                    connectorColor,
                    Offset(spineX, junctionY),
                    Offset(nodeX, junctionY),
                    strokeWidth = 1.dp.toPx(),
                )
            }
            .padding(start = 24.dp, top = 8.dp),
        content = content,
    )
}

@Composable
private fun TopicNode(title: String, source: String, root: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (root) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (root) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                title,
                style = if (root) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
            )
            Text(source, style = MaterialTheme.typography.labelMedium)
        }
    }
}
