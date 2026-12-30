package com.example.dailylearn.feature.journey.presentation

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.ActivityNotFoundException
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat as AndroidDateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyPanel
import com.example.dailylearn.feature.journey.domain.FLAME_REMINDER_CHANNEL
import java.util.Calendar

@Composable
internal fun FlameReminderScreen(model: FlameReminderViewModel, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val switchLabel = stringResource(R.string.flame_enable)
    val loadingLabel = stringResource(R.string.journey_loading)
    var canNotify by remember { mutableStateOf(notificationsAvailable(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) canNotify = notificationsAvailable(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canNotify = notificationsAvailable(context)
        model.setEnabled(true)
    }
    var chooseTime by rememberSaveable { mutableStateOf(false) }
    FeatureScreen(stringResource(R.string.flame_title), onBack) {
        Text(stringResource(R.string.flame_heading), style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.flame_intro), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (state.loading) {
            CircularProgressIndicator(Modifier.semantics { contentDescription = loadingLabel })
        } else if (state.failed) {
            StudyPanel {
                Text(stringResource(R.string.flame_error), color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = model::retry) { Text(stringResource(R.string.journey_retry)) }
            }
        } else {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val wide = maxWidth >= 300.dp
                    Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val status = when {
                                !state.settings.enabled -> R.string.flame_off
                                !canNotify -> R.string.flame_permission_title
                                else -> R.string.flame_on
                            }
                            Text(stringResource(status),
                                style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            val description = when {
                                !state.settings.enabled -> stringResource(R.string.flame_hero_off)
                                !canNotify -> stringResource(R.string.flame_permission_description)
                                else -> stringResource(R.string.flame_hero_on,
                                    formattedTime(context, state.settings.hour, state.settings.minute))
                            }
                            Text(description, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        if (wide) Image(painterResource(R.drawable.journey_pet), null, Modifier.size(100.dp))
                    }
                }
            }
            StudyPanel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.flame_enable), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.flame_enable_description), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = state.settings.enabled, enabled = !state.saving,
                        modifier = Modifier.semantics { contentDescription = switchLabel },
                        onCheckedChange = { checked ->
                            if (checked && Build.VERSION.SDK_INT >= 33 && !canNotify) {
                                requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else model.setEnabled(checked)
                        })
                }
            }
            StudyPanel {
                Text(stringResource(R.string.flame_time_label), style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
                Text(formattedTime(context, state.settings.hour, state.settings.minute), style = MaterialTheme.typography.headlineMedium)
                OutlinedButton(onClick = { chooseTime = true }, enabled = !state.saving) {
                    Text(stringResource(R.string.flame_time_change))
                }
            }
            if (state.settings.enabled && !canNotify) StudyPanel {
                Text(stringResource(R.string.flame_permission_title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.flame_permission_description), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = {
                    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        "package:${context.packageName}".toUri())
                    val intent = if (Build.VERSION.SDK_INT >= 26) {
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    } else fallback
                    try { context.startActivity(intent) } catch (_: ActivityNotFoundException) {
                        context.startActivity(fallback)
                    }
                }) { Text(stringResource(R.string.flame_open_settings)) }
            }
            StudyPanel {
                Text(stringResource(R.string.flame_how_title), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.flame_how_description), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (chooseTime) TimeDialog(state.settings.hour, state.settings.minute, { chooseTime = false }) { hour, minute ->
        chooseTime = false
        model.setTime(hour, minute)
    }
}

private fun notificationsAvailable(context: android.content.Context): Boolean {
    if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
    if (Build.VERSION.SDK_INT >= 26) {
        val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel(FLAME_REMINDER_CHANNEL)
        if (channel?.importance == NotificationManager.IMPORTANCE_NONE) return false
    }
    return true
}

private fun formattedTime(context: android.content.Context, hour: Int, minute: Int): String = AndroidDateFormat.getTimeFormat(context).format(
    Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute) }.time)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(hour: Int, minute: Int, dismiss: () -> Unit, save: (Int, Int) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute,
        is24Hour = AndroidDateFormat.is24HourFormat(context))
    AlertDialog(onDismissRequest = dismiss, title = { Text(stringResource(R.string.flame_time_dialog)) },
        text = { TimeInput(state = state) },
        confirmButton = { TextButton(onClick = { save(state.hour, state.minute) }) { Text(stringResource(R.string.flame_save)) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.flame_cancel)) } })
}
