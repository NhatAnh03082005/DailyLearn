package com.example.dailylearn.feature.account.scan

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.dailylearn.R
import com.example.dailylearn.core.data.ErrorCode
import com.example.dailylearn.core.ui.FeatureScreen
import com.example.dailylearn.core.ui.StudyError
import com.example.dailylearn.feature.account.scan.presentation.ScanCameraDialog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** F-TL01 capture pages or pick images before review. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScanScreen(model: ScanViewModel, onReview: () -> Unit, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var capturePath by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraUnavailable by rememberSaveable { mutableStateOf(false) }
    var showCamera by rememberSaveable { mutableStateOf(false) }
    var deniedCamera by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        showCamera = granted
        deniedCamera = !granted
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        capturePath?.let { model.onCaptured(File(it), success) }
        capturePath = null
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        model.onImagesPicked(uris)
    }
    if (showCamera) {
        ScanCameraDialog(
            onClose = { showCamera = false },
            newFile = model::newCaptureFile,
            onCaptured = {
                showCamera = false
                model.onCaptured(it, true)
            },
            onFallback = {
                showCamera = false
                val file = model.newCaptureFile()
                capturePath = file.path
                cameraUnavailable = !launchCamera(context, file) { camera.launch(it) }
                if (cameraUnavailable) capturePath = null
            },
        )
    }
    FeatureScreen(stringResource(R.string.scan_title), onBack) {
        Text(stringResource(R.string.scan_intro))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !state.isSaving && state.pages.size < ScanEdits.MAX_PAGES,
                onClick = {
                    cameraUnavailable = false
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        deniedCamera = false
                        showCamera = true
                    } else permission.launch(Manifest.permission.CAMERA)
                },
            ) { Text(stringResource(R.string.scan_capture)) }
            OutlinedButton(onClick = { gallery.launch("image/*") }, enabled = !state.isSaving) {
                Text(stringResource(R.string.scan_pick_images))
            }
        }
        if (cameraUnavailable) Text(stringResource(R.string.scan_camera_unavailable), color = MaterialTheme.colorScheme.error)
        if (deniedCamera) Text(stringResource(R.string.scan_camera_permission), color = MaterialTheme.colorScheme.error)
        if (state.isPageLimitReached) {
            Text(stringResource(R.string.scan_page_limit, ScanEdits.MAX_PAGES), color = MaterialTheme.colorScheme.error)
        }
        state.error?.let { if (it == ErrorCode.INVALID_INPUT) Text(stringResource(R.string.scan_invalid_image),
            color = MaterialTheme.colorScheme.error) else StudyError(it) }
        if (state.isImporting) CircularProgressIndicator()
        if (state.pages.isEmpty()) {
            Text(stringResource(R.string.scan_empty))
        } else {
            Text(stringResource(R.string.scan_page_count, state.pages.size), style = MaterialTheme.typography.titleMedium)
            state.pages.forEachIndexed { index, page -> PageRow(index, page, state.pages.size, model) }
            Button(onClick = onReview, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.scan_review)) }
        }
    }
}

/** F05 step 2 (screen “Review multi-page scan”): crop, rotate, straighten, enhance, compare and fix OCR, save. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScanReviewScreen(model: ScanViewModel, onSaved: (String) -> Unit, onBack: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.savedDocumentId) { state.savedDocumentId?.let(onSaved) }
    FeatureScreen(stringResource(R.string.scan_review_title), onBack) {
        if (state.pages.isEmpty()) {
            Text(stringResource(R.string.scan_empty))
            return@FeatureScreen
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.pages.forEachIndexed { index, page ->
                FilterChip(
                    selected = page.pageId == state.selectedPageId,
                    onClick = { model.onSelectPage(page.pageId) },
                    label = { Text(stringResource(R.string.scan_page_label, index + 1)) },
                )
            }
        }
        val page = state.selectedPage
        if (page != null) {
            val index = state.pages.indexOf(page)
            Text(stringResource(R.string.scan_adjust_title, index + 1), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.scan_corners_hint))
            val preview = state.preview
            if (preview == null) {
                CircularProgressIndicator()
            } else {
                // Capped so a tall page leaves room for the controls and recognised text on a phone screen.
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CornerEditor(
                        image = preview,
                        corners = page.corners,
                        description = stringResource(R.string.scan_corners_description, index + 1),
                        onCornersChanged = model::onCornersChanged,
                        modifier = Modifier.heightIn(max = 420.dp),
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { model.onRotate(false) }) { Text(stringResource(R.string.scan_rotate_left)) }
                TextButton(onClick = { model.onRotate(true) }) { Text(stringResource(R.string.scan_rotate_right)) }
                TextButton(onClick = model::onResetCorners) { Text(stringResource(R.string.scan_reset_crop)) }
                FilterChip(
                    selected = page.enhanceContrast,
                    onClick = model::onToggleContrast,
                    label = { Text(stringResource(R.string.scan_contrast)) },
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { model.onMovePage(page.pageId, -1) }, enabled = index > 0) {
                    Text(stringResource(R.string.scan_move_earlier))
                }
                TextButton(onClick = { model.onMovePage(page.pageId, 1) }, enabled = index < state.pages.lastIndex) {
                    Text(stringResource(R.string.scan_move_later))
                }
                TextButton(onClick = { model.onDeletePage(page.pageId) }) { Text(stringResource(R.string.scan_delete_page)) }
            }
            Text(stringResource(R.string.scan_result_title), style = MaterialTheme.typography.titleMedium)
            if (page.isProcessing) LinearProgressIndicator(Modifier.fillMaxWidth())
            ProcessedImage(
                page,
                stringResource(R.string.scan_processed_description, index + 1),
                Modifier.fillMaxWidth().heightIn(max = 280.dp),
            )
            Text(stringResource(R.string.scan_ocr_title), style = MaterialTheme.typography.titleMedium)
            when (page.ocrStatus) {
                OcrStatus.PENDING, OcrStatus.RUNNING -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text(stringResource(R.string.scan_ocr_running), Modifier.padding(start = 8.dp))
                }
                OcrStatus.FAILED -> Text(stringResource(R.string.scan_ocr_failed), color = MaterialTheme.colorScheme.error)
                OcrStatus.DONE -> if (page.ocrText.isBlank() && !page.isTextEdited) Text(stringResource(R.string.scan_ocr_empty))
            }
            OutlinedTextField(
                value = page.ocrText,
                onValueChange = { model.onOcrTextChanged(page.pageId, it) },
                label = { Text(stringResource(R.string.scan_ocr_text)) },
                supportingText = {
                    Text(stringResource(if (page.isTextEdited) R.string.scan_ocr_edited else R.string.scan_ocr_hint))
                },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            if (page.ocrStatus == OcrStatus.RUNNING) {
                TextButton(onClick = { model.onCancelOcr(page.pageId) }) { Text(stringResource(R.string.assessment_cancel)) }
            } else {
                val canRead = page.processedPath != null && !page.isProcessing
                TextButton(onClick = { model.onRetryOcr(page.pageId) }, enabled = canRead) {
                    Text(stringResource(R.string.scan_ocr_retry))
                }
                if (model.advancedOcrAvailable && canRead) {
                    Text(stringResource(R.string.assessment_advanced_notice), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { model.onAdvancedOcr(page.pageId, layout = false) }) {
                        Text(stringResource(R.string.scan_ocr_advanced_text))
                    }
                    TextButton(onClick = { model.onAdvancedOcr(page.pageId, layout = true) }) {
                        Text(stringResource(R.string.scan_ocr_advanced_layout))
                    }
                }
            }
        }
        OutlinedTextField(
            value = state.documentName,
            onValueChange = model::onDocumentNameChanged,
            label = { Text(stringResource(R.string.scan_document_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        state.error?.let { StudyError(it) }
        if (state.isSaving) LinearProgressIndicator(Modifier.fillMaxWidth())
        val defaultNamePrefix = stringResource(R.string.scan_default_name_prefix)
        Button(onClick = { model.onSave(defaultNamePrefix) }, enabled = state.canSave, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.scan_save, state.pages.size))
        }
    }
}

@Composable
private fun PageRow(index: Int, page: ScanPage, total: Int, model: ScanViewModel) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ProcessedImage(page, stringResource(R.string.scan_processed_description, index + 1), Modifier.size(72.dp))
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                Text(stringResource(R.string.scan_page_label, index + 1), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(
                        when {
                            page.isProcessing -> R.string.scan_status_processing
                            page.ocrStatus == OcrStatus.RUNNING || page.ocrStatus == OcrStatus.PENDING -> R.string.scan_ocr_running
                            page.ocrStatus == OcrStatus.FAILED -> R.string.scan_ocr_failed
                            else -> R.string.scan_status_ready
                        }
                    )
                )
                Row {
                    TextButton(onClick = { model.onMovePage(page.pageId, -1) }, enabled = index > 0) {
                        Text(stringResource(R.string.scan_move_earlier))
                    }
                    TextButton(onClick = { model.onMovePage(page.pageId, 1) }, enabled = index < total - 1) {
                        Text(stringResource(R.string.scan_move_later))
                    }
                    TextButton(onClick = { model.onDeletePage(page.pageId) }) { Text(stringResource(R.string.scan_delete_page)) }
                }
            }
        }
    }
}

@Composable
private fun ProcessedImage(page: ScanPage, description: String, modifier: Modifier) {
    val path = page.processedPath
    val image by produceState<ImageBitmap?>(null, path) {
        value = path?.let { withContext(Dispatchers.IO) { BitmapFactory.decodeFile(it)?.asImageBitmap() } }
    }
    val bitmap = image
    if (bitmap == null) {
        CircularProgressIndicator(modifier.padding(16.dp))
    } else {
        Image(bitmap, contentDescription = description, contentScale = ContentScale.Fit, modifier = modifier)
    }
}

private fun launchCamera(context: Context, file: File, launch: (android.net.Uri) -> Unit): Boolean {
    if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) return false
    return try {
        launch(FileProvider.getUriForFile(context, context.packageName + ".scanfiles", file))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
