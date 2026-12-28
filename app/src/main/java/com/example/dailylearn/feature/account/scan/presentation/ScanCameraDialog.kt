package com.example.dailylearn.feature.account.scan.presentation

import android.view.Surface as AndroidSurface
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.dailylearn.R
import java.io.File

@Composable
internal fun ScanCameraDialog(
    onClose: () -> Unit,
    newFile: () -> File,
    onCaptured: (File) -> Unit,
    onFallback: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val executor = remember(context) { ContextCompat.getMainExecutor(context) }
    val previewView = remember(context) {
        PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
    }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var running by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var attached by remember { mutableStateOf(false) }

    DisposableEffect(context, lifecycle) {
        attached = true
        val ready = ProcessCameraProvider.getInstance(context.applicationContext)
        val viewfinder = Preview.Builder().build()
        val camera = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
        var provider: ProcessCameraProvider? = null
        ready.addListener({
            if (attached) {
                try {
                    val available = ready.get().also { provider = it }
                    val preferred = if (available.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else CameraSelector.DEFAULT_FRONT_CAMERA
                    viewfinder.setSurfaceProvider(previewView.surfaceProvider)
                    available.bindToLifecycle(lifecycle, preferred, viewfinder, camera)
                    capture = camera
                } catch (_: Exception) {
                    failed = true
                }
            }
        }, executor)
        onDispose {
            attached = false
            provider?.unbind(viewfinder, camera)
        }
    }

    Dialog(onDismissRequest = { if (!running) onClose() }) {
        Surface(shape = MaterialTheme.shapes.medium) {
            Column(Modifier.padding(12.dp)) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f))
                if (failed) Text(stringResource(R.string.scan_camera_unavailable), color = MaterialTheme.colorScheme.error)
                Row {
                    Button(enabled = !running && capture != null, onClick = {
                        val camera = capture ?: return@Button
                        val file = newFile()
                        running = true
                        camera.targetRotation = previewView.display?.rotation ?: AndroidSurface.ROTATION_0
                        camera.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(), executor,
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    running = false
                                    if (attached) onCaptured(file) else file.delete()
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    file.delete()
                                    running = false
                                    if (attached) failed = true
                                }
                            })
                    }) { Text(stringResource(R.string.scan_capture)) }
                    TextButton(enabled = !running, onClick = onClose) {
                        Text(stringResource(R.string.assessment_cancel))
                    }
                }
                if (failed) TextButton(enabled = !running, onClick = onFallback) {
                    Text(stringResource(R.string.scan_system_camera))
                }
            }
        }
    }
}
