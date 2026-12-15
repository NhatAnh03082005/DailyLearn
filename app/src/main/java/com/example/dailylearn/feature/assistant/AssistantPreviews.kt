package com.example.dailylearn.feature.assistant

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.dailylearn.R
import com.example.dailylearn.core.model.DeviceSession
import com.example.dailylearn.core.model.DeviceSessionStatus
import com.example.dailylearn.core.model.QuotaSnapshot
import com.example.dailylearn.core.ui.FeatureScreen

@Composable
internal fun QuotaPreviewScreen(
    quota: QuotaSnapshot,
    onBack: () -> Unit,
) {
    AssistantPreviewScaffold(R.string.assistant_quota_title, onBack) {
        PreviewInfoCard(
            title = stringResource(R.string.assistant_quota_current_plan),
            body = stringResource(
                R.string.assistant_quota_summary,
                quota.aiRequestsRemaining,
                quota.storageBytesUsed / 1024,
            ),
        )
        PreviewInfoCard(
            title = stringResource(R.string.assistant_quota_breakdown_title),
            body = stringResource(R.string.assistant_quota_breakdown_body),
        )
        PreviewInfoCard(
            title = stringResource(R.string.assistant_quota_history_title),
            body = stringResource(R.string.assistant_quota_history_sample),
        )
        Button(enabled = false, onClick = {}) {
            Text(stringResource(R.string.assistant_quota_upgrade))
        }
    }
}

@Composable
internal fun DeviceSessionPreviewScreen(
    currentDevice: DeviceSession,
    onBack: () -> Unit,
) {
    AssistantPreviewScaffold(R.string.assistant_devices_title, onBack) {
        PreviewInfoCard(
            title = stringResource(R.string.assistant_devices_policy_title),
            body = stringResource(R.string.assistant_devices_policy_body),
        )
        val currentStatus = if (currentDevice.status == DeviceSessionStatus.ACTIVE) {
            stringResource(R.string.assistant_device_active)
        } else {
            stringResource(R.string.assistant_device_revoked)
        }
        PreviewInfoCard(
            title = currentDevice.deviceName,
            body = stringResource(R.string.assistant_device_meta, currentDevice.deviceId, currentStatus),
        )
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.assistant_device_sample_name),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(
                        R.string.assistant_device_meta,
                        "demo-tablet",
                        stringResource(R.string.assistant_device_active),
                    )
                )
                OutlinedButton(enabled = false, onClick = {}) {
                    Text(stringResource(R.string.assistant_device_revoke))
                }
            }
        }
        PreviewInfoCard(
            title = stringResource(R.string.assistant_devices_log_title),
            body = stringResource(R.string.assistant_devices_log_sample),
        )
    }
}

@Composable
private fun AssistantPreviewScaffold(
    @StringRes title: Int,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    FeatureScreen(stringResource(title), onBack) {
        Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            shape = MaterialTheme.shapes.small,
        ) {
            Text(
                stringResource(R.string.assistant_preview_label),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        content()
    }
}

@Composable
private fun PreviewInfoCard(title: String, body: String) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body)
        }
    }
}
